package com.coachingcenter.app.data

import androidx.room.withTransaction
import com.coachingcenter.app.CoachingApp
import com.coachingcenter.app.data.db.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Defaults {
    const val CENTER = "Coaching Center"
    const val PRESENT = "Dear Parent, {student} is PRESENT today ({date}) at {time}. - {center}"
    const val ABSENT = "Dear Parent, {student} is ABSENT today ({date}). Please contact {center} {contact}"
    const val FEE = "Dear Parent, fee reminder for {student} ({class}). Monthly fee: Rs {fee}. Outstanding: Rs {due}. - {center}"
    const val INTERVAL = "3"
}

data class DashboardData(
    val students: Int, val classes: Int, val presentToday: Int, val absentToday: Int, val attendancePercent: Int,
    val expected: Long, val received: Long, val remaining: Long,
    val smsSent: Int, val smsFailed: Int, val smsPending: Int,
    val feeSeries: List<Pair<String, Long>>, val attendanceSeries: List<Pair<String, Int>>
)

fun displayDate(iso: String): String = try {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("dd MMM yyyy"))
} catch (e: Exception) { iso }

fun monthLabel(ym: YearMonth): String =
    ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + ym.year

class Repo(private val app: CoachingApp) {
    private val db get() = app.database

    suspend fun setting(name: String, default: String): String =
        db.settingDao().get(name)?.takeIf { it.isNotBlank() } ?: default

    suspend fun settingRaw(name: String): String = db.settingDao().get(name) ?: ""

    suspend fun saveSetting(name: String, value: String) = db.settingDao().put(AppSetting(name, value))

    fun render(template: String, vars: Map<String, String>): String {
        var out = template
        for ((k, v) in vars) out = out.replace("{" + k + "}", v)
        return out.trim()
    }

    private fun cleanPhone(p: String) = p.filter { it.isDigit() || it == '+' }
    private fun validPhone(p: String) = p.count { it.isDigit() } >= 7

    // ---------- students ----------
    suspend fun addStudent(s: StudentEntity) = db.studentDao().insert(s)

    suspend fun updateStudent(s: StudentEntity) = db.withTransaction {
        db.studentDao().update(s)
        db.feeDao().updateUnpaidFee(s.id, YearMonth.now().toString(), s.monthlyFee)
    }

    // ---------- attendance + SMS ----------
    /** Saves attendance once per student/day and queues one SMS per newly saved student. Returns SMS queued. */
    suspend fun saveAttendance(classId: Long, date: String, marks: Map<Long, Boolean>): Int {
        val students = db.studentDao().rowsByClass(classId)
        val center = setting(SettingKeys.CENTER_NAME, Defaults.CENTER)
        val contact = settingRaw(SettingKeys.CENTER_CONTACT)
        val tplP = setting(SettingKeys.TPL_PRESENT, Defaults.PRESENT)
        val tplA = setting(SettingKeys.TPL_ABSENT, Defaults.ABSENT)
        val dateText = displayDate(date)
        val timeText = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"))
        var queued = 0
        db.withTransaction {
            val existing = db.attendanceDao().forClassDate(classId, date).map { it.studentId }.toSet()
            val toSave = students.filter { it.id !in existing && marks.containsKey(it.id) }
            val ids = db.attendanceDao().insertAll(
                toSave.map { AttendanceEntity(studentId = it.id, classId = classId, date = date, present = marks[it.id] == true) }
            )
            val sms = ArrayList<SmsQueueEntity>()
            for (i in toSave.indices) {
                if (ids[i] == -1L) continue
                val s = toSave[i]
                val present = marks[s.id] == true
                val vars = mapOf(
                    "student" to s.name, "father" to s.fatherName, "class" to s.className,
                    "center" to center, "contact" to contact, "date" to dateText, "time" to timeText
                )
                val phone = cleanPhone(s.parentMobile)
                val ok = validPhone(phone)
                sms.add(
                    SmsQueueEntity(
                        studentId = s.id, phone = phone,
                        message = render(if (present) tplP else tplA, vars),
                        type = "ATTENDANCE", refKey = "ATT:${s.id}:$date",
                        status = if (ok) "PENDING" else "FAILED",
                        error = if (ok) null else "Missing or invalid parent mobile number"
                    )
                )
            }
            val r = db.smsDao().insertAll(sms)
            queued = r.count { it != -1L }
        }
        return queued
    }

    // ---------- fees ----------
    /** Fee tracking for a student starts from the later of admission month and the month added to the app. */
    suspend fun ensureFeeRecords(upTo: YearMonth) {
        val list = ArrayList<FeeRecordEntity>()
        for (s in db.studentDao().all()) {
            val admission = try { YearMonth.from(LocalDate.parse(s.admissionDate)) } catch (e: Exception) { upTo }
            val created = YearMonth.from(
                java.time.Instant.ofEpochMilli(s.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            )
            var m = if (admission.isAfter(created)) admission else created
            while (!m.isAfter(upTo)) {
                list.add(FeeRecordEntity(studentId = s.id, month = m.toString(), amountDue = s.monthlyFee))
                m = m.plusMonths(1)
            }
        }
        if (list.isNotEmpty()) db.feeDao().insertRecords(list)
    }

    suspend fun recordPayment(row: FeeRow, amount: Long, note: String): Boolean = db.withTransaction {
        val rec = db.feeDao().get(row.recordId) ?: return@withTransaction false
        if (amount <= 0 || amount > rec.amountDue - rec.amountPaid) return@withTransaction false
        db.paymentDao().insert(PaymentEntity(studentId = row.studentId, month = row.month, amount = amount, note = note))
        db.feeDao().addPaid(row.recordId, amount)
        true
    }

    /** One reminder per student per day. Uses each student's saved fee and real outstanding balance. */
    suspend fun enqueueFeeReminders(rows: List<FeeRow>): Int {
        val center = setting(SettingKeys.CENTER_NAME, Defaults.CENTER)
        val contact = settingRaw(SettingKeys.CENTER_CONTACT)
        val tpl = setting(SettingKeys.TPL_FEE, Defaults.FEE)
        val today = LocalDate.now().toString()
        val timeText = LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"))
        val sms = rows.filter { it.outstanding > 0 }.map { r ->
            val phone = cleanPhone(r.parentMobile)
            val ok = validPhone(phone)
            val vars = mapOf(
                "student" to r.studentName, "father" to r.fatherName, "class" to r.className,
                "center" to center, "contact" to contact, "date" to displayDate(today), "time" to timeText,
                "fee" to r.amountDue.toString(), "paid" to r.amountPaid.toString(),
                "due" to r.outstanding.toString(), "month" to monthLabel(YearMonth.parse(r.month))
            )
            SmsQueueEntity(
                studentId = r.studentId, phone = phone, message = render(tpl, vars), type = "FEE",
                refKey = "FEE:${r.studentId}:${r.month}:$today",
                status = if (ok) "PENDING" else "FAILED",
                error = if (ok) null else "Missing or invalid parent mobile number"
            )
        }
        return db.smsDao().insertAll(sms).count { it != -1L }
    }

    // ---------- dashboard ----------
    suspend fun dashboard(): DashboardData {
        val now = YearMonth.now()
        ensureFeeRecords(now)
        val today = LocalDate.now().toString()
        val expected = db.feeDao().expected(now.toString())
        val received = db.feeDao().received(now.toString())
        val feeSeries = ArrayList<Pair<String, Long>>()
        val attSeries = ArrayList<Pair<String, Int>>()
        for (i in 5 downTo 0) {
            val m = now.minusMonths(i.toLong())
            val label = m.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            feeSeries.add(label to db.feeDao().received(m.toString()))
            attSeries.add(label to percent(m))
        }
        return DashboardData(
            students = db.studentDao().count(), classes = db.classDao().count(),
            presentToday = db.attendanceDao().presentOn(today), absentToday = db.attendanceDao().absentOn(today),
            attendancePercent = percent(now),
            expected = expected, received = received, remaining = (expected - received).coerceAtLeast(0),
            smsSent = db.smsDao().countStatus("SENT"), smsFailed = db.smsDao().countStatus("FAILED"),
            smsPending = db.smsDao().countStatus("PENDING"),
            feeSeries = feeSeries, attendanceSeries = attSeries
        )
    }

    private suspend fun percent(m: YearMonth): Int {
        val total = db.attendanceDao().totalLike("$m%")
        if (total == 0) return 0
        return db.attendanceDao().presentLike("$m%") * 100 / total
    }
}
