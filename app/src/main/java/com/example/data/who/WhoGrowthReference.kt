package com.example.data.who

import com.example.data.db.VaccinationEntity
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class GrowthMetric(val label: String, val unit: String) {
    WEIGHT("Weight", "kg"),
    HEIGHT("Height", "cm"),
    HEAD("Head", "cm")
}

data class WhoPercentileRow(
    val month: Int,
    val p3: Double,
    val p15: Double,
    val p50: Double,
    val p85: Double,
    val p97: Double
)

data class WhoAssessment(
    val percentile: Int,
    val label: String
)

/**
 * WHO Child Growth Standards (0-24 months) reference curves for Boys and Girls,
 * plus Indian Academy of Pediatrics (IAP) immunization schedule generator.
 */
object WhoGrowthReference {

    // Weight-for-age (kg), WHO 0-24m
    private val weightBoys = listOf(
        WhoPercentileRow(0, 2.5, 2.9, 3.3, 3.9, 4.3),
        WhoPercentileRow(2, 4.4, 4.9, 5.6, 6.3, 7.0),
        WhoPercentileRow(4, 5.6, 6.2, 7.0, 7.9, 8.6),
        WhoPercentileRow(6, 6.4, 7.1, 7.9, 8.9, 9.7),
        WhoPercentileRow(9, 7.2, 8.0, 8.9, 10.0, 10.9),
        WhoPercentileRow(12, 7.8, 8.6, 9.6, 10.8, 11.8),
        WhoPercentileRow(15, 8.4, 9.2, 10.3, 11.6, 12.6),
        WhoPercentileRow(18, 8.9, 9.8, 10.9, 12.3, 13.5),
        WhoPercentileRow(21, 9.4, 10.3, 11.5, 13.0, 14.3),
        WhoPercentileRow(24, 9.8, 10.8, 12.2, 13.7, 15.1)
    )

    private val weightGirls = listOf(
        WhoPercentileRow(0, 2.4, 2.8, 3.2, 3.7, 4.2),
        WhoPercentileRow(2, 4.0, 4.5, 5.1, 5.8, 6.5),
        WhoPercentileRow(4, 5.1, 5.7, 6.4, 7.3, 8.1),
        WhoPercentileRow(6, 5.8, 6.5, 7.3, 8.3, 9.2),
        WhoPercentileRow(9, 6.6, 7.3, 8.2, 9.3, 10.4),
        WhoPercentileRow(12, 7.1, 7.9, 8.9, 10.2, 11.3),
        WhoPercentileRow(15, 7.7, 8.5, 9.6, 10.9, 12.2),
        WhoPercentileRow(18, 8.2, 9.1, 10.2, 11.7, 13.0),
        WhoPercentileRow(21, 8.7, 9.6, 10.9, 12.4, 13.8),
        WhoPercentileRow(24, 9.2, 10.2, 11.5, 13.1, 14.6)
    )

    // Length/Height-for-age (cm), WHO 0-24m
    private val heightBoys = listOf(
        WhoPercentileRow(0, 46.3, 47.9, 49.9, 51.8, 53.4),
        WhoPercentileRow(2, 54.7, 56.4, 58.4, 60.5, 62.2),
        WhoPercentileRow(4, 60.0, 61.7, 63.9, 66.0, 67.8),
        WhoPercentileRow(6, 63.6, 65.4, 67.6, 69.8, 71.6),
        WhoPercentileRow(9, 67.7, 69.6, 72.0, 74.3, 76.2),
        WhoPercentileRow(12, 71.3, 73.3, 75.7, 78.2, 80.2),
        WhoPercentileRow(15, 74.4, 76.6, 79.1, 81.7, 83.9),
        WhoPercentileRow(18, 77.2, 79.5, 82.3, 85.0, 87.3),
        WhoPercentileRow(21, 79.7, 82.2, 85.1, 88.0, 90.5),
        WhoPercentileRow(24, 82.1, 84.7, 87.8, 90.9, 93.4)
    )

    private val heightGirls = listOf(
        WhoPercentileRow(0, 45.6, 47.2, 49.1, 51.1, 52.7),
        WhoPercentileRow(2, 53.2, 54.9, 57.1, 59.2, 60.9),
        WhoPercentileRow(4, 58.0, 59.9, 62.1, 64.3, 66.2),
        WhoPercentileRow(6, 61.5, 63.4, 65.7, 68.1, 70.0),
        WhoPercentileRow(9, 65.6, 67.7, 70.1, 72.6, 74.7),
        WhoPercentileRow(12, 69.2, 71.4, 74.0, 76.6, 78.9),
        WhoPercentileRow(15, 72.3, 74.7, 77.5, 80.2, 82.6),
        WhoPercentileRow(18, 75.2, 77.7, 80.7, 83.6, 86.1),
        WhoPercentileRow(21, 77.9, 80.5, 83.7, 86.7, 89.4),
        WhoPercentileRow(24, 80.3, 83.1, 86.4, 89.6, 92.3)
    )

    // Head circumference-for-age (cm), WHO 0-24m
    private val headBoys = listOf(
        WhoPercentileRow(0, 32.1, 33.1, 34.5, 35.8, 36.9),
        WhoPercentileRow(2, 36.8, 37.9, 39.1, 40.4, 41.5),
        WhoPercentileRow(4, 39.3, 40.4, 41.6, 42.9, 44.0),
        WhoPercentileRow(6, 41.0, 42.1, 43.3, 44.6, 45.7),
        WhoPercentileRow(9, 42.6, 43.7, 45.0, 46.3, 47.4),
        WhoPercentileRow(12, 43.6, 44.8, 46.1, 47.4, 48.5),
        WhoPercentileRow(15, 44.4, 45.5, 46.9, 48.2, 49.4),
        WhoPercentileRow(18, 44.9, 46.1, 47.4, 48.8, 50.0),
        WhoPercentileRow(21, 45.3, 46.5, 47.9, 49.3, 50.5),
        WhoPercentileRow(24, 45.7, 46.9, 48.3, 49.7, 50.9)
    )

    private val headGirls = listOf(
        WhoPercentileRow(0, 31.7, 32.7, 33.9, 35.1, 36.1),
        WhoPercentileRow(2, 35.8, 36.9, 38.3, 39.6, 40.7),
        WhoPercentileRow(4, 38.2, 39.3, 40.6, 42.0, 43.1),
        WhoPercentileRow(6, 39.7, 40.8, 42.2, 43.6, 44.8),
        WhoPercentileRow(9, 41.2, 42.4, 43.8, 45.2, 46.4),
        WhoPercentileRow(12, 42.3, 43.5, 44.9, 46.3, 47.5),
        WhoPercentileRow(15, 43.1, 44.3, 45.7, 47.1, 48.4),
        WhoPercentileRow(18, 43.7, 44.9, 46.2, 47.7, 48.9),
        WhoPercentileRow(21, 44.1, 45.3, 46.7, 48.2, 49.4),
        WhoPercentileRow(24, 44.6, 45.8, 47.2, 48.6, 49.9)
    )

    fun referenceCurves(metric: GrowthMetric, gender: String): List<WhoPercentileRow> {
        val isGirl = gender.equals("Girl", ignoreCase = true)
        return when (metric) {
            GrowthMetric.WEIGHT -> if (isGirl) weightGirls else weightBoys
            GrowthMetric.HEIGHT -> if (isGirl) heightGirls else heightBoys
            GrowthMetric.HEAD -> if (isGirl) headGirls else headBoys
        }
    }

    fun interpolateRow(metric: GrowthMetric, gender: String, ageMonths: Double): WhoPercentileRow {
        val curves = referenceCurves(metric, gender)
        val clamped = ageMonths.coerceIn(0.0, 24.0)
        val upperIdx = curves.indexOfFirst { it.month >= clamped }.takeIf { it >= 0 } ?: curves.lastIndex
        if (upperIdx == 0) return curves.first()
        val lower = curves[upperIdx - 1]
        val upper = curves[upperIdx]
        val span = (upper.month - lower.month).toDouble().coerceAtLeast(1.0)
        val t = ((clamped - lower.month) / span).coerceIn(0.0, 1.0)
        fun lerp(a: Double, b: Double) = a + (b - a) * t
        return WhoPercentileRow(
            month = clamped.roundToInt(),
            p3 = lerp(lower.p3, upper.p3),
            p15 = lerp(lower.p15, upper.p15),
            p50 = lerp(lower.p50, upper.p50),
            p85 = lerp(lower.p85, upper.p85),
            p97 = lerp(lower.p97, upper.p97)
        )
    }

    fun assessPercentile(
        metric: GrowthMetric,
        gender: String,
        ageMonths: Double,
        value: Double
    ): WhoAssessment {
        val row = interpolateRow(metric, gender, ageMonths)
        // Estimate SD from p50 to p85 / p15 (1.0364 sigma)
        val sdUpper = (row.p85 - row.p50) / 1.0364
        val sdLower = (row.p50 - row.p15) / 1.0364
        val sd = (if (value >= row.p50) sdUpper else sdLower).coerceAtLeast(0.05)
        val z = (value - row.p50) / sd
        val pct = (normalCdf(z) * 100.0).roundToInt().coerceIn(1, 99)
        val band = when {
            pct < 3 -> "Below 3rd"
            pct < 15 -> "${pct}th %ile · Low-normal"
            pct <= 85 -> "${pct}th %ile · WHO Normal"
            pct <= 97 -> "${pct}th %ile · High-normal"
            else -> "Above 97th"
        }
        return WhoAssessment(percentile = pct, label = band)
    }

    private fun normalCdf(z: Double): Double {
        // Abramowitz & Stegun approximation
        val sign = if (z < 0) -1.0 else 1.0
        val x = abs(z) / sqrt(2.0)
        val t = 1.0 / (1.0 + 0.3275911 * x)
        val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
        return 0.5 * (1.0 + sign * y)
    }

    /**
     * Builds the Indian Academy of Pediatrics (IAP) standard infant immunization schedule
     * computed dynamically from the baby's Date of Birth.
     */
    fun buildIapIndiaSchedule(dobMillis: Long): List<VaccinationEntity> {
        fun addDays(days: Int): Long = Calendar.getInstance().apply {
            timeInMillis = dobMillis
            add(Calendar.DAY_OF_YEAR, days)
        }.timeInMillis

        fun addMonths(months: Int): Long = Calendar.getInstance().apply {
            timeInMillis = dobMillis
            add(Calendar.MONTH, months)
        }.timeInMillis

        data class Spec(val name: String, val dose: String, val dueMillis: Long, val notes: String)

        val specs = listOf(
            Spec("BCG", "Birth Dose", addDays(0), "At birth · Protection against Tuberculosis"),
            Spec("OPV (Oral Polio)", "Zero Dose", addDays(0), "At birth · Oral Polio Vaccine"),
            Spec("Hepatitis B", "Birth Dose", addDays(0), "Within 24 hours of birth"),
            Spec("Pentavalent (DTwP/DTaP + Hib + Hep B)", "Dose 1", addDays(42), "6 weeks · IAP Primary Series"),
            Spec("IPV (Inactivated Polio)", "Dose 1", addDays(42), "6 weeks"),
            Spec("Rotavirus", "Dose 1", addDays(42), "6 weeks · Oral drops"),
            Spec("PCV (Pneumococcal)", "Dose 1", addDays(42), "6 weeks"),
            Spec("Pentavalent (DTwP/DTaP + Hib + Hep B)", "Dose 2", addDays(70), "10 weeks"),
            Spec("IPV (Inactivated Polio)", "Dose 2", addDays(70), "10 weeks"),
            Spec("Rotavirus", "Dose 2", addDays(70), "10 weeks"),
            Spec("PCV (Pneumococcal)", "Dose 2", addDays(70), "10 weeks"),
            Spec("Pentavalent (DTwP/DTaP + Hib + Hep B)", "Dose 3", addDays(98), "14 weeks"),
            Spec("IPV (Inactivated Polio)", "Dose 3", addDays(98), "14 weeks"),
            Spec("Rotavirus", "Dose 3", addDays(98), "14 weeks"),
            Spec("PCV (Pneumococcal)", "Dose 3", addDays(98), "14 weeks"),
            Spec("Influenza (IIV)", "Dose 1", addMonths(6), "6 months"),
            Spec("Typhoid Conjugate (TCV)", "Dose 1", addMonths(6), "6–9 months"),
            Spec("MMR (Measles, Mumps, Rubella)", "Dose 1", addMonths(9), "9 months"),
            Spec("Hepatitis A", "Dose 1", addMonths(12), "12 months"),
            Spec("PCV Booster", "Booster", addMonths(15), "15 months"),
            Spec("MMR", "Dose 2", addMonths(15), "15 months"),
            Spec("Varicella (Chickenpox)", "Dose 1", addMonths(15), "15 months"),
            Spec("DTwP/DTaP + IPV + Hib", "Booster 1", addMonths(18), "16–18 months")
        )

        val now = System.currentTimeMillis()
        return specs.map {
            VaccinationEntity(
                vaccineName = it.name,
                doseNumber = it.dose,
                administeredDateMillis = null,
                nextDueDateMillis = it.dueMillis,
                centreOrDoctor = "",
                notes = it.notes,
                isCompleted = false,
                reminderEnabled = true,
                createdAt = now
            )
        }
    }
}
