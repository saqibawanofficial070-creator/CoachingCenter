package com.coachingcenter.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.coachingcenter.app.data.DashboardData
import com.coachingcenter.app.license.LicenseState

@Composable
fun DashboardScreen(license: LicenseState.Active) {
    val app = appContext()
    val data by produceState<DashboardData?>(initialValue = null) { value = app.repo.dashboard() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val d = data
        if (d == null) {
            Box(Modifier.fillMaxWidth().padding(40.dp)) { CircularProgressIndicator(Modifier.align(androidx.compose.ui.Alignment.Center)) }
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigStat("Students", d.students.toString(), Modifier.weight(1f))
            BigStat("Classes", d.classes.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigStat("Present today", d.presentToday.toString(), Modifier.weight(1f), GreenOk)
            BigStat("Absent today", d.absentToday.toString(), Modifier.weight(1f), RedBad)
        }
        BigStat("Attendance this month", "${d.attendancePercent}%", Modifier.fillMaxWidth())

        SectionCard("Fees this month") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigStat("Expected", "Rs ${d.expected}", Modifier.weight(1f))
                BigStat("Received", "Rs ${d.received}", Modifier.weight(1f), GreenOk)
            }
            BigStat("Remaining", "Rs ${d.remaining}", Modifier.fillMaxWidth(), RedBad)
        }

        SectionCard("Fees received (last 6 months)") {
            BarChart(d.feeSeries.map { it.first to it.second.toFloat() }, MaterialTheme.colorScheme.primary) { it.toLong().toString() }
        }
        SectionCard("Attendance % (last 6 months)") {
            BarChart(d.attendanceSeries.map { it.first to it.second.toFloat() }, MaterialTheme.colorScheme.secondary) { "${it.toInt()}%" }
        }

        SectionCard("SMS statistics") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigStat("Sent", d.smsSent.toString(), Modifier.weight(1f), GreenOk)
                BigStat("Failed", d.smsFailed.toString(), Modifier.weight(1f), RedBad)
                BigStat("Pending", d.smsPending.toString(), Modifier.weight(1f), OrangeWarn)
            }
        }

        SectionCard("License") {
            Text("Valid until ${formatDateTime(license.record.expiresAt)}")
            Text("${daysLeft(license.remainingMs)} day(s) remaining")
        }
    }
}

@Composable
private fun BigStat(title: String, value: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Card(modifier) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = color)
        }
    }
}
