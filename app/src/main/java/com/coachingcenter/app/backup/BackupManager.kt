package com.coachingcenter.app.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Process
import androidx.documentfile.provider.DocumentFile
import androidx.sqlite.db.SimpleSQLiteQuery
import com.coachingcenter.app.CoachingApp
import com.coachingcenter.app.data.db.AppDatabase
import com.coachingcenter.app.data.db.balance
import com.coachingcenter.app.data.displayDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupResult(val ok: Boolean, val message: String)

/**
 * All files go to a user-chosen location through the Storage Access Framework, inside a folder named CoachingCenter.
 * The license is never part of any backup, so restoring cannot reset or extend it.
 */
class BackupManager(private val context: Context) {
    private val app = context.applicationContext as CoachingApp
    private val db get() = app.database

    companion object {
        const val FOLDER = "CoachingCenter"
        const val DB_FILE = "CompleteBackup.db"
        private const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        private val REQUIRED_TABLES = listOf("classes", "students", "attendance", "fee_records", "payments", "sms_queue", "settings")

        fun restartApp(context: Context) {
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            intent?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
            if (intent != null) context.startActivity(intent)
            Process.killProcess(Process.myPid())
        }
    }

    fun folderName(tree: Uri): String? = DocumentFile.fromTreeUri(context, tree)?.name

    /** Finds or creates the CoachingCenter folder inside the chosen location. */
    private fun targetDir(tree: Uri, create: Boolean): DocumentFile? {
        val root = DocumentFile.fromTreeUri(context, tree) ?: return null
        if (root.name == FOLDER) return root
        root.findFile(FOLDER)?.takeIf { it.isDirectory }?.let { return it }
        return if (create) root.createDirectory(FOLDER) else null
    }

    private fun write(dir: DocumentFile, name: String, mime: String, body: (OutputStream) -> Unit) {
        dir.findFile(name)?.delete()
        val f = dir.createFile(mime, name) ?: throw IllegalStateException("Cannot create $name")
        val os = context.contentResolver.openOutputStream(f.uri, "w") ?: throw IllegalStateException("Cannot write $name")
        os.use(body)
    }

    private suspend fun exportExcel(dir: DocumentFile) {
        val students = db.studentDao().rows()
        val studentNames = db.studentDao().all().associate { it.id to it.name }
        write(dir, "Students.xlsx", XLSX) {
            XlsxWriter.write(it, "Students",
                listOf("ID", "Name", "Father Name", "Class", "Monthly Fee", "Parent Mobile", "Admission Date"),
                students.map { s -> listOf(s.id, s.name, s.fatherName, s.className, s.monthlyFee, s.parentMobile, s.admissionDate) })
        }
        val classes = db.classDao().rows()
        write(dir, "Classes.xlsx", XLSX) {
            XlsxWriter.write(it, "Classes", listOf("ID", "Class Name", "Students"),
                classes.map { c -> listOf(c.id, c.name, c.studentCount) })
        }
        val att = db.attendanceDao().exportRows()
        write(dir, "Attendance.xlsx", XLSX) {
            XlsxWriter.write(it, "Attendance", listOf("Date", "Student", "Class", "Status"),
                att.map { a -> listOf(a.date, a.studentName, a.className, if (a.present) "Present" else "Absent") })
        }
        val fees = db.feeDao().allRows()
        write(dir, "Fees.xlsx", XLSX) {
            XlsxWriter.write(it, "Fees",
                listOf("Month", "Student", "Class", "Fee Due", "Paid", "Balance", "Total Outstanding", "Status"),
                fees.map { f ->
                    val status = if (f.balance <= 0) "Paid" else if (f.amountPaid > 0) "Partial" else "Due"
                    listOf(f.month, f.studentName, f.className, f.amountDue, f.amountPaid, f.balance, f.outstanding, status)
                })
        }
        val pays = db.paymentDao().allRows()
        val dt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        write(dir, "Payments.xlsx", XLSX) {
            XlsxWriter.write(it, "Payments", listOf("Paid On", "Fee Month", "Student", "Class", "Amount", "Note"),
                pays.map { p -> listOf(dt.format(Date(p.paidAt)), p.month, p.studentName, p.className, p.amount, p.note) })
        }
        val sms = db.smsDao().all()
        write(dir, "SMS_History.xlsx", XLSX) {
            XlsxWriter.write(it, "SMS History",
                listOf("Time", "Student", "Phone", "Type", "Status", "Attempts", "Message", "Error"),
                sms.map { m ->
                    listOf(dt.format(Date(m.updatedAt)), studentNames[m.studentId] ?: "", m.phone, m.type, m.status,
                        m.attempts, m.message, m.error ?: "")
                })
        }
    }

    private fun writeDbCopy(dir: DocumentFile) {
        // Merge the write-ahead log into the main file so the copy is complete.
        db.openHelper.writableDatabase.query(SimpleSQLiteQuery("PRAGMA wal_checkpoint(TRUNCATE)")).use { it.moveToFirst() }
        val src = context.getDatabasePath(AppDatabase.DB_NAME)
        write(dir, DB_FILE, "application/octet-stream") { out -> src.inputStream().use { it.copyTo(out) } }
    }

    suspend fun backupAll(tree: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val dir = targetDir(tree, true) ?: return@withContext BackupResult(false, "Cannot open the chosen folder. Choose it again in Settings.")
            exportExcel(dir)
            writeDbCopy(dir)
            app.prefs.lastBackup = System.currentTimeMillis()
            BackupResult(true, "Saved 6 Excel files and $DB_FILE in the $FOLDER folder.")
        } catch (e: Exception) {
            BackupResult(false, "Backup failed: ${e.message}")
        }
    }

    suspend fun exportExcelOnly(tree: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val dir = targetDir(tree, true) ?: return@withContext BackupResult(false, "Cannot open the chosen folder.")
            exportExcel(dir)
            BackupResult(true, "Excel reports saved in the $FOLDER folder.")
        } catch (e: Exception) {
            BackupResult(false, "Export failed: ${e.message}")
        }
    }

    /** Looks for CompleteBackup.db in the chosen folder or in its CoachingCenter sub-folder. */
    fun findBackupFile(tree: Uri): Uri? {
        val dir = targetDir(tree, false) ?: return null
        return dir.findFile(DB_FILE)?.takeIf { it.isFile }?.uri
    }

    /**
     * Validates the file, then replaces the current database. Never touches the license.
     * Messages that were pending in the backup are marked Failed so nothing is sent automatically after a restore.
     */
    suspend fun restore(source: Uri): BackupResult = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "restore_candidate.db")
        try {
            val input = context.contentResolver.openInputStream(source)
                ?: return@withContext BackupResult(false, "Cannot read the selected file.")
            input.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }

            val check = SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                val names = ArrayList<String>()
                check.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                    while (c.moveToNext()) names.add(c.getString(0))
                }
                val missing = REQUIRED_TABLES.filter { it !in names }
                if (missing.isNotEmpty()) return@withContext BackupResult(false, "This is not a valid Coaching Center backup.")
                if (check.version > 1) return@withContext BackupResult(false, "Backup was made by a newer app version. Update the app first.")
                check.execSQL("UPDATE sms_queue SET status='FAILED', error='Restored from backup - retry if needed' WHERE status IN ('PENDING','SENDING')")
            } finally {
                check.close()
            }

            AppDatabase.closeInstance()
            val target = context.getDatabasePath(AppDatabase.DB_NAME)
            File(target.path + "-wal").delete()
            File(target.path + "-shm").delete()
            File(target.path + "-journal").delete()
            tmp.copyTo(target, overwrite = true)
            BackupResult(true, "Restore complete. The app will restart.")
        } catch (e: Exception) {
            BackupResult(false, "Restore failed: ${e.message}")
        } finally {
            tmp.delete()
        }
    }
}
