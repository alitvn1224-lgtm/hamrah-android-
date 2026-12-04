package com.hamrah.app

data class ModelTier(
    val id: String,
    val title: String,
    val subtitle: String,
    val modelName: String,
    val downloadBytes: Long,
    val downloadUrl: String,
    val description: String,
    val recommended: Boolean = false
)

object ModelCatalog {
    val tiers = listOf(
        ModelTier(
            id = "economy",
            title = "اقتصادی",
            subtitle = "حدود ۴۸۴ مگابایت",
            modelName = "Qwen3-0.6B Q4_K_M",
            downloadBytes = 484_000_000L,
            downloadUrl = "https://huggingface.co/tensorblock/Qwen_Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf?download=true",
            description = "برای گوشی‌های کم‌حافظه‌تر؛ پاسخ‌گویی سبک‌تر"
        ),
        ModelTier(
            id = "balanced",
            title = "متعادل",
            subtitle = "حدود ۱٫۲۸ گیگابایت",
            modelName = "Qwen3-1.7B Q4_K_M",
            downloadBytes = 1_280_000_000L,
            downloadUrl = "https://huggingface.co/tensorblock/Qwen_Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf?download=true",
            description = "تعادل بهتر بین کیفیت پاسخ و مصرف حافظه",
            recommended = true
        ),
        ModelTier(
            id = "powerful",
            title = "قدرتمند",
            subtitle = "حدود ۵٫۰۳ گیگابایت",
            modelName = "Qwen3-8B Q4_K_M",
            downloadBytes = 5_030_000_000L,
            downloadUrl = "https://huggingface.co/bartowski/Qwen_Qwen3-8B-GGUF/resolve/main/Qwen_Qwen3-8B-Q4_K_M.gguf?download=true",
            description = "برای گوشی‌های بسیار پرقدرت؛ نیازمند RAM و فضای ذخیره‌سازی زیاد"
        )
    )
}