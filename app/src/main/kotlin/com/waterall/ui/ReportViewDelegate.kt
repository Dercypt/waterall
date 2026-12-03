package com.waterall.ui

import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.waterall.R
import com.waterall.databinding.ActivityMainBinding
import com.waterall.domain.calculator.ZoneConsensusCalculator
import com.waterall.domain.model.GroundTruthReport
import com.waterall.domain.model.TapFlowStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Screen delegate handling Crowdsourced Tap Flow & Pressure Verification UI (Feature 3).
 *
 * Encapsulates report submission form validation, report instantiation satisfying
 * Law 4 validity invariants, in-memory repository dispatch, persistent report caching,
 * and immediate user feedback notifications.
 */
class ReportViewDelegate(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val viewModel: MainViewModel,
    private val userPreferences: UserPreferences,
    private val onReportSubmitted: (GroundTruthReport) -> Unit = {}
) : ViewDelegate {

    private val failedReportIds = mutableSetOf<String>()

    private fun persistReports() {
        val now = System.currentTimeMillis()
        userPreferences.saveReports(
            viewModel.reportRepository.getAllReports().filter {
                (now - it.timestamp) <= ZoneConsensusCalculator.REPORT_EXPIRATION_WINDOW_MS &&
                    it.id !in failedReportIds
            }
        )
    }

    private fun onWriteResult(report: GroundTruthReport, result: Result<Unit>) {
        val message = StatusCommunicationFormatter.formatSubmissionResult(report.zoneName, result)
        Toast.makeText(activity.applicationContext, message, Toast.LENGTH_LONG).show()
        binding.tvConsensusAcknowledgment.text = message

        if (result.isFailure) {
            failedReportIds.add(report.id)
            persistReports()
            // Give the note back for a retry, unless the user has started typing another
            if (binding.etReportNotes.text.isEmpty()) {
                binding.etReportNotes.setText(report.notes)
                binding.etReportNotes.setSelection(binding.etReportNotes.text.length)
            }
            return
        }

        val consensus = viewModel.reportRepository.getConsensus(
            zoneId = report.zoneId,
            zoneName = report.zoneName,
            currentTimeMillis = maxOf(System.currentTimeMillis(), report.timestamp)
        )
        HydroTrackNotificationHelper.showReportNotification(activity.applicationContext, report, consensus)
    }

    override fun setup() {
        binding.tvReportZoneName.text = viewModel.selectedZone.value.name

        binding.etReportNotes.bindCursorDismissOnEnter(binding.viewReport)

        binding.btnSubmitReport.setOnClickListener {
            val selectedRadioId = binding.rgWaterStatus.checkedRadioButtonId
            if (selectedRadioId == -1) {
                Toast.makeText(activity, "Select the water status at your tap.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val status = when (selectedRadioId) {
                R.id.rbStatusRunning -> TapFlowStatus.RUNNING
                R.id.rbStatusLowPressure -> TapFlowStatus.LOW_PRESSURE
                else -> TapFlowStatus.DRY
            }

            val notes = binding.etReportNotes.text.toString().trim()
            val report = viewModel.createReport(status, notes)

            binding.etReportNotes.setText("")
            binding.rgWaterStatus.clearCheck()
            binding.etReportNotes.dismissCursor(binding.viewReport)

            // Nothing is claimed as submitted until the repository confirms the write
            binding.tvConsensusAcknowledgment.visibility = View.VISIBLE
            binding.tvConsensusAcknowledgment.text = "Sending report: ${report.status.label}…"
            Toast.makeText(activity, "Sending report…", Toast.LENGTH_SHORT).show()

            // Feed report into the repository to close the feedback loop
            viewModel.reportRepository.addReport(report) { result -> onWriteResult(report, result) }
            persistReports()

            onReportSubmitted(report)
        }
    }

    override fun observeState(scope: CoroutineScope) {
        scope.launch {
            viewModel.selectedZone.collect { zone ->
                binding.tvReportZoneName.text = zone.name
            }
        }
    }

    override fun setVisible(visible: Boolean) {
        binding.viewReport.visibility = if (visible) View.VISIBLE else View.GONE
    }

    override fun onTabSelected() {
        binding.tvReportZoneName.text = viewModel.selectedZone.value.name
    }
}
