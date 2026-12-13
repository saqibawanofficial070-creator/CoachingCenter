package com.coachingcenter.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dates are stored as ISO text "yyyy-MM-dd", months as "yyyy-MM". */

@Entity(tableName = "classes", indices = [Index(value = ["name"], unique = true)])
data class ClassEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "students",
    foreignKeys = [ForeignKey(ClassEntity::class, ["id"], ["classId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("classId"), Index("name")]
)
data class StudentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val fatherName: String,
    val classId: Long,
    val monthlyFee: Long,
    val parentMobile: String,
    val admissionDate: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "attendance",
    foreignKeys = [ForeignKey(StudentEntity::class, ["id"], ["studentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["studentId", "date"], unique = true), Index("classId", "date")]
)
data class AttendanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val studentId: Long,
    val classId: Long,
    val date: String,
    val present: Boolean,
    val markedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "fee_records",
    foreignKeys = [ForeignKey(StudentEntity::class, ["id"], ["studentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["studentId", "month"], unique = true)]
)
data class FeeRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val studentId: Long,
    val month: String,
    val amountDue: Long,
    val amountPaid: Long = 0
)

@Entity(
    tableName = "payments",
    foreignKeys = [ForeignKey(StudentEntity::class, ["id"], ["studentId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("studentId"), Index("month")]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val studentId: Long,
    val month: String,
    val amount: Long,
    val paidAt: Long = System.currentTimeMillis(),
    val note: String = ""
)

/** Persistent SMS queue. refKey (e.g. "ATT:12:2026-12-11") is unique, which blocks duplicate SMS. */
@Entity(
    tableName = "sms_queue",
    indices = [Index(value = ["refKey"], unique = true), Index("status")]
)
data class SmsQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val studentId: Long?,
    val phone: String,
    val message: String,
    val type: String,               // ATTENDANCE | FEE
    val refKey: String?,
    val status: String = "PENDING", // PENDING | SENDING | SENT | FAILED
    val attempts: Int = 0,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "settings")
data class AppSetting(
    @PrimaryKey val name: String,
    val value: String
)

object SettingKeys {
    const val CENTER_NAME = "center_name"
    const val CENTER_CONTACT = "center_contact"
    const val TPL_PRESENT = "tpl_present"
    const val TPL_ABSENT = "tpl_absent"
    const val TPL_FEE = "tpl_fee"
    const val SMS_INTERVAL = "sms_interval"
}
