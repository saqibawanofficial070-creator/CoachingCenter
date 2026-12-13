package com.coachingcenter.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class ClassRow(val id: Long, val name: String, val studentCount: Int)

data class StudentRow(
    val id: Long, val name: String, val fatherName: String, val classId: Long, val className: String,
    val monthlyFee: Long, val parentMobile: String, val admissionDate: String
)

data class FeeRow(
    val recordId: Long, val studentId: Long, val studentName: String, val fatherName: String,
    val className: String, val parentMobile: String, val month: String,
    val amountDue: Long, val amountPaid: Long, val outstanding: Long
)
val FeeRow.balance: Long get() = amountDue - amountPaid

data class PaymentRow(
    val id: Long, val studentName: String, val className: String, val month: String,
    val amount: Long, val paidAt: Long, val note: String
)

data class AttendanceExportRow(val date: String, val studentName: String, val className: String, val present: Boolean)

@Dao
interface ClassDao {
    @Query("SELECT * FROM classes ORDER BY name") fun observeAll(): Flow<List<ClassEntity>>
    @Query("SELECT c.id AS id, c.name AS name, (SELECT COUNT(*) FROM students s WHERE s.classId = c.id) AS studentCount FROM classes c ORDER BY c.name")
    fun observeRows(): Flow<List<ClassRow>>
    @Query("SELECT c.id AS id, c.name AS name, (SELECT COUNT(*) FROM students s WHERE s.classId = c.id) AS studentCount FROM classes c ORDER BY c.name")
    suspend fun rows(): List<ClassRow>
    @Query("SELECT COUNT(*) FROM classes") suspend fun count(): Int
    @Query("SELECT COUNT(*) FROM students WHERE classId = :id") suspend fun studentCount(id: Long): Int
    @Insert suspend fun insert(c: ClassEntity): Long
    @Query("UPDATE classes SET name = :name WHERE id = :id") suspend fun rename(id: Long, name: String)
    @Query("DELETE FROM classes WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface StudentDao {
    @Query("SELECT s.id AS id, s.name AS name, s.fatherName AS fatherName, s.classId AS classId, c.name AS className, s.monthlyFee AS monthlyFee, s.parentMobile AS parentMobile, s.admissionDate AS admissionDate FROM students s JOIN classes c ON c.id = s.classId ORDER BY s.name")
    fun observeRows(): Flow<List<StudentRow>>
    @Query("SELECT s.id AS id, s.name AS name, s.fatherName AS fatherName, s.classId AS classId, c.name AS className, s.monthlyFee AS monthlyFee, s.parentMobile AS parentMobile, s.admissionDate AS admissionDate FROM students s JOIN classes c ON c.id = s.classId ORDER BY c.name, s.name")
    suspend fun rows(): List<StudentRow>
    @Query("SELECT s.id AS id, s.name AS name, s.fatherName AS fatherName, s.classId AS classId, c.name AS className, s.monthlyFee AS monthlyFee, s.parentMobile AS parentMobile, s.admissionDate AS admissionDate FROM students s JOIN classes c ON c.id = s.classId WHERE s.classId = :classId ORDER BY s.name")
    suspend fun rowsByClass(classId: Long): List<StudentRow>
    @Query("SELECT * FROM students") suspend fun all(): List<StudentEntity>
    @Query("SELECT * FROM students WHERE id = :id") suspend fun get(id: Long): StudentEntity?
    @Query("SELECT COUNT(*) FROM students") suspend fun count(): Int
    @Insert suspend fun insert(s: StudentEntity): Long
    @Update suspend fun update(s: StudentEntity)
    @Query("DELETE FROM students WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface AttendanceDao {
    @Query("SELECT * FROM attendance WHERE classId = :classId AND date = :date")
    suspend fun forClassDate(classId: Long, date: String): List<AttendanceEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(list: List<AttendanceEntity>): List<Long>
    @Query("SELECT COUNT(*) FROM attendance WHERE date = :date AND present = 1") suspend fun presentOn(date: String): Int
    @Query("SELECT COUNT(*) FROM attendance WHERE date = :date AND present = 0") suspend fun absentOn(date: String): Int
    @Query("SELECT COUNT(*) FROM attendance WHERE date LIKE :prefix") suspend fun totalLike(prefix: String): Int
    @Query("SELECT COUNT(*) FROM attendance WHERE date LIKE :prefix AND present = 1") suspend fun presentLike(prefix: String): Int
    @Query("SELECT a.date AS date, s.name AS studentName, c.name AS className, a.present AS present FROM attendance a JOIN students s ON s.id = a.studentId JOIN classes c ON c.id = a.classId ORDER BY a.date DESC, c.name, s.name")
    suspend fun exportRows(): List<AttendanceExportRow>
}

@Dao
interface FeeDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertRecords(list: List<FeeRecordEntity>)
    @Query("SELECT f.id AS recordId, s.id AS studentId, s.name AS studentName, s.fatherName AS fatherName, c.name AS className, s.parentMobile AS parentMobile, f.month AS month, f.amountDue AS amountDue, f.amountPaid AS amountPaid, (SELECT COALESCE(SUM(f2.amountDue - f2.amountPaid), 0) FROM fee_records f2 WHERE f2.studentId = f.studentId AND f2.month <= f.month) AS outstanding FROM fee_records f JOIN students s ON s.id = f.studentId JOIN classes c ON c.id = s.classId WHERE f.month = :month ORDER BY s.name")
    fun observeMonth(month: String): Flow<List<FeeRow>>
    @Query("SELECT f.id AS recordId, s.id AS studentId, s.name AS studentName, s.fatherName AS fatherName, c.name AS className, s.parentMobile AS parentMobile, f.month AS month, f.amountDue AS amountDue, f.amountPaid AS amountPaid, (SELECT COALESCE(SUM(f2.amountDue - f2.amountPaid), 0) FROM fee_records f2 WHERE f2.studentId = f.studentId AND f2.month <= f.month) AS outstanding FROM fee_records f JOIN students s ON s.id = f.studentId JOIN classes c ON c.id = s.classId ORDER BY f.month DESC, s.name")
    suspend fun allRows(): List<FeeRow>
    @Query("SELECT * FROM fee_records WHERE id = :id") suspend fun get(id: Long): FeeRecordEntity?
    @Query("UPDATE fee_records SET amountPaid = amountPaid + :amt WHERE id = :id") suspend fun addPaid(id: Long, amt: Long)
    @Query("UPDATE fee_records SET amountDue = :fee WHERE studentId = :studentId AND month >= :fromMonth AND amountPaid = 0")
    suspend fun updateUnpaidFee(studentId: Long, fromMonth: String, fee: Long)
    @Query("SELECT COALESCE(SUM(amountDue), 0) FROM fee_records WHERE month = :month") suspend fun expected(month: String): Long
    @Query("SELECT COALESCE(SUM(amountPaid), 0) FROM fee_records WHERE month = :month") suspend fun received(month: String): Long
}

@Dao
interface PaymentDao {
    @Insert suspend fun insert(p: PaymentEntity): Long
    @Query("SELECT p.id AS id, s.name AS studentName, c.name AS className, p.month AS month, p.amount AS amount, p.paidAt AS paidAt, p.note AS note FROM payments p JOIN students s ON s.id = p.studentId JOIN classes c ON c.id = s.classId WHERE p.month = :month ORDER BY p.paidAt DESC")
    fun observeMonth(month: String): Flow<List<PaymentRow>>
    @Query("SELECT p.id AS id, s.name AS studentName, c.name AS className, p.month AS month, p.amount AS amount, p.paidAt AS paidAt, p.note AS note FROM payments p JOIN students s ON s.id = p.studentId JOIN classes c ON c.id = s.classId ORDER BY p.paidAt DESC")
    suspend fun allRows(): List<PaymentRow>
}

@Dao
interface SmsDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(items: List<SmsQueueEntity>): List<Long>
    @Query("SELECT * FROM sms_queue ORDER BY id DESC") fun observeAll(): Flow<List<SmsQueueEntity>>
    @Query("SELECT * FROM sms_queue ORDER BY id") suspend fun all(): List<SmsQueueEntity>
    @Query("SELECT * FROM sms_queue WHERE status = 'PENDING' ORDER BY id LIMIT 1") suspend fun nextPending(): SmsQueueEntity?
    @Query("SELECT * FROM sms_queue WHERE id = :id") suspend fun get(id: Long): SmsQueueEntity?
    @Query("SELECT COUNT(*) FROM sms_queue WHERE status = 'PENDING'") suspend fun pendingCount(): Int
    @Query("SELECT COUNT(*) FROM sms_queue WHERE status = :status") suspend fun countStatus(status: String): Int
    @Query("UPDATE sms_queue SET status = :status, error = :error, attempts = attempts + :inc, updatedAt = :now WHERE id = :id")
    suspend fun setStatus(id: Long, status: String, error: String?, inc: Int, now: Long)
    @Query("UPDATE sms_queue SET status = 'FAILED', error = 'Interrupted - check Messages app, then retry', updatedAt = :now WHERE status = 'SENDING'")
    suspend fun failInterrupted(now: Long)
    @Query("UPDATE sms_queue SET status = 'PENDING', error = NULL, updatedAt = :now WHERE status = 'FAILED'") suspend fun retryAllFailed(now: Long)
    @Query("UPDATE sms_queue SET status = 'PENDING', error = NULL, updatedAt = :now WHERE id = :id AND status = 'FAILED'") suspend fun retryOne(id: Long, now: Long)
}
