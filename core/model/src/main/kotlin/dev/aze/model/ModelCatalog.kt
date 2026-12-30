package dev.aze.model

/** A model the app offers to download. The address is pinned to one revision so the checksum stays true. */
data class CatalogModel(
    val id: String,
    val name: String,
    val note: String,
    val url: String,
    val bytes: Long,
    val sha256: String,
)

object ModelCatalog {
    private fun hub(repo: String, revision: String, file: String) =
        "https://huggingface.co/litert-community/$repo/resolve/$revision/$file"

    val models = listOf(
        CatalogModel(
            "qwen3-0.6b", "Qwen3 0.6B (chhota)",
            "Sabse halka aur tez, jawab kamzor. Kam RAM wale phone ke liye.",
            hub("Qwen3-0.6B", "8d42ab5f1db14cad987fac57aeb17d070f9e180d", "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"),
            343_490_560L, "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0",
        ),
        CatalogModel(
            "gemma4-e2b", "Gemma 4 E2B (recommended)",
            "Zyadatar phones ke liye sahi. Lagbhag 6 GB ya zyada RAM.",
            hub("gemma-4-E2B-it-litert-lm", "2d74ac41a33d7da82f39f7d5720a04c68514a103", "gemma-4-E2B-it.litertlm"),
            2_588_147_712L, "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c",
        ),
        CatalogModel(
            "gemma4-e4b", "Gemma 4 E4B (bada)",
            "Behtar jawab, dheema. 12 GB jaise bade RAM wale phone ke liye.",
            hub("gemma-4-E4B-it-litert-lm", "2eee7ac325f20eb8c9ac1d0e972f7c84663062da", "gemma-4-E4B-it.litertlm"),
            3_659_530_240L, "0b2a8980ce155fd97673d8e820b4d29d9c7d99b8fa6806f425d969b145bd52e0",
        ),
    )
}
