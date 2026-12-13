package com.coachingcenter.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ClassEntity::class, StudentEntity::class, AttendanceEntity::class,
        FeeRecordEntity::class, PaymentEntity::class, SmsQueueEntity::class, AppSetting::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun settingDao(): SettingDao
    abstract fun classDao(): ClassDao
    abstract fun studentDao(): StudentDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun feeDao(): FeeDao
    abstract fun paymentDao(): PaymentDao
    abstract fun smsDao(): SmsDao

    companion object {
        const val DB_NAME = "coaching.db"

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, DB_NAME)
                .build().also { instance = it }
        }

        fun closeInstance() = synchronized(this) {
            instance?.close()
            instance = null
        }
    }
}
