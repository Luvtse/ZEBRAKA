package com.example.core.contracts

import com.example.model.ChoiceAction
import com.example.model.DreamChoice
import com.example.model.DreamMood

const val CONTRACT_SCHEMA_VERSION = "1.0.0"

/**
 * Canonical error codes shared across Android, Cloud Functions, and Admin Web.
 */
enum class ZebrakaErrorCode(val wireValue: String) {
    UNAUTHENTICATED("UNAUTHENTICATED"),
    PERMISSION_DENIED("PERMISSION_DENIED"),
    INSUFFICIENT_CREDITS("INSUFFICIENT_CREDITS"),
    FREE_LIMIT_REACHED("FREE_LIMIT_REACHED"),
    PAYMENT_PENDING("PAYMENT_PENDING"),
    PAYMENT_FAILED("PAYMENT_FAILED"),
    INVALID_PAYMENT("INVALID_PAYMENT"),
    GENERATION_FAILED("GENERATION_FAILED"),
    LANGUAGE_UNSUPPORTED("LANGUAGE_UNSUPPORTED"),
    RATE_LIMITED("RATE_LIMITED"),
    RESOURCE_NOT_FOUND("RESOURCE_NOT_FOUND"),
    VALIDATION_ERROR("VALIDATION_ERROR"),
    INTERNAL_ERROR("INTERNAL_ERROR");

    companion object {
        fun fromWireValue(value: String): ZebrakaErrorCode? =
            entries.firstOrNull { it.wireValue.equals(value.trim(), ignoreCase = true) }
    }
}

data class ApiError(
    val code: ZebrakaErrorCode,
    val message: String,
    val details: Map<String, String> = emptyMap(),
)

/**
 * Standard backend response envelope aligned with the Zebraka Master Blueprint.
 */
data class ApiResponse<T>(
    val success: Boolean,
    val data: T? = null,
    val error: ApiError? = null,
    val timestamp: String,
    val requestId: String,
) {
    companion object {
        fun <T> ok(
            data: T,
            timestamp: String,
            requestId: String,
        ): ApiResponse<T> = ApiResponse(
            success = true,
            data = data,
            error = null,
            timestamp = timestamp,
            requestId = requestId,
        )

        fun <T> fail(
            code: ZebrakaErrorCode,
            message: String,
            timestamp: String,
            requestId: String,
            details: Map<String, String> = emptyMap(),
        ): ApiResponse<T> = ApiResponse(
            success = false,
            data = null,
            error = ApiError(code = code, message = message, details = details),
            timestamp = timestamp,
            requestId = requestId,
        )
    }
}

enum class SupportedLanguage(val wireValue: String) {
    ENGLISH("en"),
    AMHARIC("am");

    companion object {
        fun fromWireValue(value: String): SupportedLanguage? =
            entries.firstOrNull { it.wireValue.equals(value.trim(), ignoreCase = true) }
    }
}

enum class StoryStatus(val wireValue: String) {
    IN_PROGRESS("in_progress"),
    COMPLETED("completed"),
    DELETED("deleted"),
}

enum class PlanTier(val wireValue: String) {
    FREE("free"),
    PREMIUM("premium"),
}

enum class AccountStatus(val wireValue: String) {
    ACTIVE("active"),
    SUSPENDED("suspended"),
    PENDING_DELETION("pending_deletion"),
    DELETED("deleted"),
}

enum class CreditTransactionType(val wireValue: String) {
    FREE_ALLOCATION("FREE_ALLOCATION"),
    PURCHASE("PURCHASE"),
    RESERVATION("RESERVATION"),
    GENERATION_DEDUCTION("GENERATION_DEDUCTION"),
    REFUND("REFUND"),
    ADMIN_ADJUSTMENT("ADMIN_ADJUSTMENT"),
    EXPIRATION("EXPIRATION"),
}

enum class PaymentOrderStatus(val wireValue: String) {
    CREATED("created"),
    PENDING("pending"),
    SUCCEEDED("succeeded"),
    FAILED("failed"),
    EXPIRED("expired"),
    REFUNDED("refunded"),
}

enum class PaymentProvider(val wireValue: String) {
    CHAPA("chapa"),
}

enum class SupportedCurrency(val wireValue: String) {
    ETB("ETB"),
    USD("USD"),
}

enum class AdminRole(val wireValue: String) {
    SUPER_ADMIN("SUPER_ADMIN"),
    ADMIN("ADMIN"),
    FINANCE_ADMIN("FINANCE_ADMIN"),
    CONTENT_MODERATOR("CONTENT_MODERATOR"),
    ANALYST("ANALYST"),
}

enum class AdminPermission(val wireValue: String) {
    USERS_READ("users.read"),
    USERS_SUSPEND("users.suspend"),
    PAYMENTS_READ("payments.read"),
    PAYMENTS_VERIFY("payments.verify"),
    PAYMENTS_REFUND("payments.refund"),
    CREDITS_READ("credits.read"),
    CREDITS_ADJUST("credits.adjust"),
    PRICING_READ("pricing.read"),
    PRICING_WRITE("pricing.write"),
    AI_USAGE_READ("ai_usage.read"),
    LANGUAGES_READ("languages.read"),
    LANGUAGES_WRITE("languages.write"),
    MODERATION_READ("moderation.read"),
    MODERATION_ACTION("moderation.action"),
    ANALYTICS_READ("analytics.read"),
    SETTINGS_READ("settings.read"),
    SETTINGS_WRITE("settings.write"),
    ADMIN_ROLES_MANAGE("admin_roles.manage"),
    AUDIT_LOGS_READ("audit_logs.read"),
}

/**
 * Configurable entitlement snapshot mirrored from backend configuration.
 */
data class EntitlementConfig(
    val planTier: PlanTier,
    val monthlyStoryGenerations: Int,
    val scenesPerStory: Int,
    val watermarkFreeSharing: Boolean,
    val premiumThemesEnabled: Boolean,
    val advancedStoryStylesEnabled: Boolean,
    val extendedHistoryEnabled: Boolean,
) {
    companion object {
        val DEFAULT_FREE = EntitlementConfig(
            planTier = PlanTier.FREE,
            monthlyStoryGenerations = 3,
            scenesPerStory = 3,
            watermarkFreeSharing = false,
            premiumThemesEnabled = false,
            advancedStoryStylesEnabled = false,
            extendedHistoryEnabled = false,
        )

        val DEFAULT_PREMIUM = EntitlementConfig(
            planTier = PlanTier.PREMIUM,
            monthlyStoryGenerations = 30,
            scenesPerStory = 5,
            watermarkFreeSharing = true,
            premiumThemesEnabled = true,
            advancedStoryStylesEnabled = true,
            extendedHistoryEnabled = true,
        )
    }
}

/**
 * Canonical structured story scene contract (compatible with MVP 4-field JSON
 * and extended with optional story_id, scene_number, and is_final_scene).
 */
data class StorySceneContract(
    val storyId: String? = null,
    val sceneNumber: Int? = null,
    val sceneTitle: String,
    val sceneDescription: String,
    val mood: DreamMood,
    val choices: List<StoryChoiceContract>,
    val isFinalScene: Boolean? = null,
)

data class StoryChoiceContract(
    val text: String,
    val nextAction: ChoiceAction,
) {
    fun toDreamChoice(): DreamChoice = DreamChoice(text = text, nextAction = nextAction)
}
