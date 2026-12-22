/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cryndal.browser.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "HyperAi"

enum class AiThinkingLevel(
    val id: String,
    val label: String,
    val bnLabel: String,
    val openAiEffort: String,
    val tokenBudget: Int
) {
    OFF("off", "Off", "বন্ধ", "none", 0),
    LOW("low", "Low", "কম", "low", 1024),
    MEDIUM("medium", "Medium", "মাঝারি", "medium", 6144),
    HIGH("high", "High", "বেশি", "high", 16384);

    companion object {
        fun fromId(id: String?): AiThinkingLevel =
            entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

enum class CustomApiProvider(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val quickModels: List<String>,
    val requiresApiKey: Boolean = true,
    val freeApiKeyUrl: String = "",
    val freeTierNote: String = ""
) {
    OPENAI(
        id = "openai",
        label = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        quickModels = listOf("gpt-4o-mini", "gpt-4o", "o4-mini", "o3-mini", "gpt-4.1-mini")
    ),
    OPENROUTER(
        id = "openrouter",
        label = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openai/gpt-4o-mini",
        quickModels = listOf(
            "openai/gpt-4o-mini",
            "meta-llama/llama-3.3-70b-instruct:free",
            "deepseek/deepseek-chat-v3-0324:free",
            "deepseek/deepseek-r1:free",
            "anthropic/claude-3.7-sonnet"
        ),
        freeApiKeyUrl = "https://openrouter.ai/settings/keys",
        freeTierNote = "30+ free :free models (50 req/day, no card)"
    ),
    KILO_GATEWAY(
        id = "kilo",
        label = "Kilo AI Gateway",
        defaultBaseUrl = "https://ai-gateway.kilo.ai/api/v1",
        defaultModel = "anthropic/claude-sonnet-4.5",
        quickModels = listOf(
            "anthropic/claude-sonnet-4.5",
            "openai/gpt-4o-mini",
            "deepseek/deepseek-chat",
            "google/gemini-2.5-flash"
        ),
        freeApiKeyUrl = "https://app.kilo.ai",
        freeTierNote = "Auto Free tier & free account credits"
    ),
    ANTHROPIC(
        id = "anthropic",
        label = "Anthropic / Claude",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-7-sonnet-latest",
        quickModels = listOf(
            "claude-3-7-sonnet-latest",
            "claude-3-5-sonnet-latest",
            "claude-3-5-haiku-latest",
            "claude-sonnet-4-20250514"
        )
    ),
    DEEPSEEK(
        id = "deepseek",
        label = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        quickModels = listOf("deepseek-chat", "deepseek-reasoner")
    ),
    GROQ(
        id = "groq",
        label = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        quickModels = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "qwen/qwen3-32b",
            "deepseek-r1-distill-llama-70b"
        ),
        freeApiKeyUrl = "https://console.groq.com/keys",
        freeTierNote = "Free fast Llama/Qwen/DeepSeek tier (no card)"
    ),
    MISTRAL(
        id = "mistral",
        label = "Mistral AI",
        defaultBaseUrl = "https://api.mistral.ai/v1",
        defaultModel = "mistral-small-latest",
        quickModels = listOf("mistral-small-latest", "mistral-large-latest", "codestral-latest", "pixtral-12b-2409")
    ),
    XAI(
        id = "xai",
        label = "xAI / Grok",
        defaultBaseUrl = "https://api.x.ai/v1",
        defaultModel = "grok-3-mini-beta",
        quickModels = listOf("grok-3-mini-beta", "grok-3-beta", "grok-2-latest", "grok-2-vision-latest")
    ),
    PERPLEXITY(
        id = "perplexity",
        label = "Perplexity",
        defaultBaseUrl = "https://api.perplexity.ai",
        defaultModel = "sonar-pro",
        quickModels = listOf("sonar-pro", "sonar", "sonar-reasoning-pro", "sonar-reasoning")
    ),
    TOGETHER(
        id = "together",
        label = "Together AI",
        defaultBaseUrl = "https://api.together.xyz/v1",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo",
        quickModels = listOf(
            "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            "deepseek-ai/DeepSeek-V3",
            "deepseek-ai/DeepSeek-R1",
            "Qwen/Qwen2.5-72B-Instruct-Turbo"
        ),
        freeApiKeyUrl = "https://api.together.ai/settings/api-keys",
        freeTierNote = "Signup trial credits for open-weight models"
    ),
    CEREBRAS(
        id = "cerebras",
        label = "Cerebras",
        defaultBaseUrl = "https://api.cerebras.ai/v1",
        defaultModel = "llama-3.3-70b",
        quickModels = listOf("llama-3.3-70b", "llama3.1-8b", "qwen-3-32b"),
        freeApiKeyUrl = "https://cloud.cerebras.ai",
        freeTierNote = "Trial promotional credits for fast inference"
    ),
    FIREWORKS(
        id = "fireworks",
        label = "Fireworks AI",
        defaultBaseUrl = "https://api.fireworks.ai/inference/v1",
        defaultModel = "accounts/fireworks/models/llama-v3p3-70b-instruct",
        quickModels = listOf(
            "accounts/fireworks/models/llama-v3p3-70b-instruct",
            "accounts/fireworks/models/deepseek-v3",
            "accounts/fireworks/models/deepseek-r1"
        ),
        freeApiKeyUrl = "https://fireworks.ai/account/api-keys",
        freeTierNote = "$1 free trial credit for new accounts"
    ),
    COHERE(
        id = "cohere",
        label = "Cohere",
        defaultBaseUrl = "https://api.cohere.com/v2",
        defaultModel = "command-a-03-2025",
        quickModels = listOf("command-a-03-2025", "command-r-plus-08-2024", "command-r-08-2024"),
        freeApiKeyUrl = "https://dashboard.cohere.com/api-keys",
        freeTierNote = "Free Trial API key (1,000 calls/mo, no card)"
    ),
    NVIDIA_NIM(
        id = "nvidia",
        label = "NVIDIA NIM",
        defaultBaseUrl = "https://integrate.api.nvidia.com/v1",
        defaultModel = "meta/llama-3.3-70b-instruct",
        quickModels = listOf("meta/llama-3.3-70b-instruct", "deepseek-ai/deepseek-r1", "qwen/qwq-32b"),
        freeApiKeyUrl = "https://build.nvidia.com",
        freeTierNote = "Free developer prototyping API key (no card)"
    ),
    SAMBANOVA(
        id = "sambanova",
        label = "SambaNova",
        defaultBaseUrl = "https://api.sambanova.ai/v1",
        defaultModel = "Meta-Llama-3.3-70B-Instruct",
        quickModels = listOf("Meta-Llama-3.3-70B-Instruct", "DeepSeek-R1", "DeepSeek-V3-0324"),
        freeApiKeyUrl = "https://cloud.sambanova.ai/apis",
        freeTierNote = "Free tier / developer trial credits"
    ),
    SILICONFLOW(
        id = "siliconflow",
        label = "SiliconFlow",
        defaultBaseUrl = "https://api.siliconflow.cn/v1",
        defaultModel = "deepseek-ai/DeepSeek-V3",
        quickModels = listOf("deepseek-ai/DeepSeek-V3", "deepseek-ai/DeepSeek-R1", "Qwen/Qwen2.5-72B-Instruct"),
        freeApiKeyUrl = "https://cloud.siliconflow.com/account/ak",
        freeTierNote = "Free $0 models + signup bonus credits"
    ),
    ALIBABA_QWEN(
        id = "qwen",
        label = "Alibaba Qwen",
        defaultBaseUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-plus",
        quickModels = listOf("qwen-plus", "qwen-turbo", "qwen-max", "qwq-plus")
    ),
    MOONSHOT(
        id = "moonshot",
        label = "Moonshot / Kimi",
        defaultBaseUrl = "https://api.moonshot.ai/v1",
        defaultModel = "moonshot-v1-8k",
        quickModels = listOf("moonshot-v1-8k", "moonshot-v1-32k", "kimi-latest")
    ),
    ZHIPU_GLM(
        id = "zhipu",
        label = "Zhipu GLM",
        defaultBaseUrl = "https://open.bigmodel.cn/api/paas/v4",
        defaultModel = "glm-4-flash",
        quickModels = listOf("glm-4-flash", "glm-4-plus", "glm-z1-flash"),
        freeApiKeyUrl = "https://open.bigmodel.cn/usercenter/apikeys",
        freeTierNote = "Free GLM-4-Flash API access"
    ),
    GITHUB_MODELS(
        id = "github",
        label = "GitHub Models",
        defaultBaseUrl = "https://models.inference.ai.azure.com",
        defaultModel = "gpt-4o",
        quickModels = listOf("gpt-4o", "gpt-4o-mini", "DeepSeek-R1", "Meta-Llama-3.3-70B-Instruct")
    ),
    HUGGINGFACE(
        id = "huggingface",
        label = "Hugging Face",
        defaultBaseUrl = "https://api-inference.huggingface.co/v1",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct",
        quickModels = listOf("meta-llama/Llama-3.3-70B-Instruct", "Qwen/Qwen2.5-72B-Instruct", "deepseek-ai/DeepSeek-R1")
    ),
    CLOUDFLARE(
        id = "cloudflare",
        label = "Cloudflare AI",
        defaultBaseUrl = "https://api.cloudflare.com/client/v4/accounts",
        defaultModel = "@cf/meta/llama-3.3-70b-instruct-fp8-fast",
        quickModels = listOf("@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/meta/llama-3.1-8b-instruct", "@cf/deepseek-ai/deepseek-r1-distill-qwen-32b"),
        freeApiKeyUrl = "https://dash.cloudflare.com/profile/api-tokens",
        freeTierNote = "10,000 free Neurons/day on Workers AI"
    ),
    DEEPINFRA(
        id = "deepinfra",
        label = "DeepInfra",
        defaultBaseUrl = "https://api.deepinfra.com/v1/openai",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct",
        quickModels = listOf(
            "meta-llama/Llama-3.3-70B-Instruct",
            "deepseek-ai/DeepSeek-V3",
            "deepseek-ai/DeepSeek-R1",
            "Qwen/Qwen2.5-72B-Instruct"
        )
    ),
    NEBIUS(
        id = "nebius",
        label = "Nebius AI Studio",
        defaultBaseUrl = "https://api.studio.nebius.com/v1",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct",
        quickModels = listOf(
            "meta-llama/Llama-3.3-70B-Instruct",
            "deepseek-ai/DeepSeek-V3",
            "deepseek-ai/DeepSeek-R1"
        )
    ),
    NOVITA(
        id = "novita",
        label = "Novita AI",
        defaultBaseUrl = "https://api.novita.ai/v3/openai",
        defaultModel = "deepseek/deepseek-r1",
        quickModels = listOf("deepseek/deepseek-r1", "deepseek/deepseek_v3", "meta-llama/llama-3.3-70b-instruct")
    ),
    HYPERBOLIC(
        id = "hyperbolic",
        label = "Hyperbolic",
        defaultBaseUrl = "https://api.hyperbolic.xyz/v1",
        defaultModel = "deepseek-ai/DeepSeek-V3",
        quickModels = listOf("deepseek-ai/DeepSeek-V3", "deepseek-ai/DeepSeek-R1", "meta-llama/Llama-3.3-70B-Instruct")
    ),
    BASETEN(
        id = "baseten",
        label = "Baseten",
        defaultBaseUrl = "https://inference.baseten.co/v1",
        defaultModel = "deepseek-ai/DeepSeek-V3",
        quickModels = listOf("deepseek-ai/DeepSeek-V3", "deepseek-ai/DeepSeek-R1", "meta-llama/Llama-3.3-70B-Instruct")
    ),
    LAMBDA_LABS(
        id = "lambda",
        label = "Lambda AI",
        defaultBaseUrl = "https://api.lambda.ai/v1",
        defaultModel = "llama3.3-70b-instruct-fp8",
        quickModels = listOf("llama3.3-70b-instruct-fp8", "deepseek-r1-671b", "qwen25-coder-32b-instruct")
    ),
    FEATHERLESS(
        id = "featherless",
        label = "Featherless AI",
        defaultBaseUrl = "https://api.featherless.ai/v1",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct",
        quickModels = listOf("meta-llama/Llama-3.3-70B-Instruct", "Qwen/Qwen2.5-72B-Instruct")
    ),
    CHUTES(
        id = "chutes",
        label = "Chutes AI",
        defaultBaseUrl = "https://llm.chutes.ai/v1",
        defaultModel = "deepseek-ai/DeepSeek-V3-0324",
        quickModels = listOf("deepseek-ai/DeepSeek-V3-0324", "deepseek-ai/DeepSeek-R1"),
        freeApiKeyUrl = "https://chutes.ai",
        freeTierNote = "Decentralized inference & community/promo tier"
    ),
    FRIENDLI(
        id = "friendli",
        label = "FriendliAI",
        defaultBaseUrl = "https://api.friendli.ai/serverless/v1",
        defaultModel = "meta-llama-3.3-70b-instruct",
        quickModels = listOf("meta-llama-3.3-70b-instruct", "meta-llama-3.1-8b-instruct")
    ),
    AI21_LABS(
        id = "ai21",
        label = "AI21 Labs",
        defaultBaseUrl = "https://api.ai21.com/studio/v1",
        defaultModel = "jamba-large-1.6",
        quickModels = listOf("jamba-large-1.6", "jamba-mini-1.6")
    ),
    VENICE_AI(
        id = "venice",
        label = "Venice AI",
        defaultBaseUrl = "https://api.venice.ai/api/v1",
        defaultModel = "llama-3.3-70b",
        quickModels = listOf("llama-3.3-70b", "deepseek-r1-671b", "qwen-2.5-qwq-32b")
    ),
    REQUESTY(
        id = "requesty",
        label = "Requesty Router",
        defaultBaseUrl = "https://router.requesty.ai/v1",
        defaultModel = "openai/gpt-4o-mini",
        quickModels = listOf("openai/gpt-4o-mini", "anthropic/claude-3-7-sonnet", "deepseek/deepseek-chat")
    ),
    AI_GATEWAY_VERCEL(
        id = "vercel_gateway",
        label = "Vercel AI Gateway",
        defaultBaseUrl = "https://ai-gateway.vercel.sh/v1",
        defaultModel = "openai/gpt-4o-mini",
        quickModels = listOf("openai/gpt-4o-mini", "anthropic/claude-3.7-sonnet", "deepseek/deepseek-r1")
    ),
    POE(
        id = "poe",
        label = "Poe API",
        defaultBaseUrl = "https://api.poe.com/v1",
        defaultModel = "GPT-4o",
        quickModels = listOf("GPT-4o", "Claude-3.7-Sonnet", "DeepSeek-R1")
    ),
    GLHF(
        id = "glhf",
        label = "GLHF Chat",
        defaultBaseUrl = "https://glhf.chat/api/openai/v1",
        defaultModel = "hf:meta-llama/Llama-3.3-70B-Instruct",
        quickModels = listOf("hf:meta-llama/Llama-3.3-70B-Instruct", "hf:deepseek-ai/DeepSeek-R1"),
        freeApiKeyUrl = "https://glhf.chat/users/settings/api",
        freeTierNote = "Free beta access to open-source vLLM models"
    ),
    SCALEWAY(
        id = "scaleway",
        label = "Scaleway AI (EU)",
        defaultBaseUrl = "https://api.scaleway.ai/v1",
        defaultModel = "llama-3.3-70b-instruct",
        quickModels = listOf("llama-3.3-70b-instruct", "deepseek-r1", "mistral-nemo-instruct-2407")
    ),
    OVH_CLOUD(
        id = "ovhcloud",
        label = "OVHcloud AI (EU)",
        defaultBaseUrl = "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1",
        defaultModel = "Llama-3.3-70B-Instruct",
        quickModels = listOf("Llama-3.3-70B-Instruct", "DeepSeek-R1-Distill-Llama-70B", "Mistral-Small-3.1-24B-Instruct-2503")
    ),
    SARVAM(
        id = "sarvam",
        label = "Sarvam AI (India)",
        defaultBaseUrl = "https://api.sarvam.ai/v1",
        defaultModel = "sarvam-m",
        quickModels = listOf("sarvam-m"),
        freeApiKeyUrl = "https://dashboard.sarvam.ai",
        freeTierNote = "Free introductory credits on signup"
    ),
    UPSTAGE(
        id = "upstage",
        label = "Upstage Solar",
        defaultBaseUrl = "https://api.upstage.ai/v1/solar",
        defaultModel = "solar-pro",
        quickModels = listOf("solar-pro", "solar-mini")
    ),
    MINIMAX(
        id = "minimax",
        label = "MiniMax",
        defaultBaseUrl = "https://api.minimax.io/v1",
        defaultModel = "MiniMax-Text-01",
        quickModels = listOf("MiniMax-Text-01", "abab6.5s-chat")
    ),
    STEPFUN(
        id = "stepfun",
        label = "StepFun",
        defaultBaseUrl = "https://api.stepfun.com/v1",
        defaultModel = "step-2-16k",
        quickModels = listOf("step-2-16k", "step-1-8k", "step-r1-v-mini")
    ),
    BAICHUAN(
        id = "baichuan",
        label = "Baichuan",
        defaultBaseUrl = "https://api.baichuan-ai.com/v1",
        defaultModel = "Baichuan4-Turbo",
        quickModels = listOf("Baichuan4-Turbo", "Baichuan4-Air", "Baichuan3-Turbo")
    ),
    YI_01(
        id = "yi",
        label = "01.AI / Yi",
        defaultBaseUrl = "https://api.lingyiwanwu.com/v1",
        defaultModel = "yi-lightning",
        quickModels = listOf("yi-lightning", "yi-large", "yi-vision")
    ),
    VOLCENGINE_ARK(
        id = "volcengine",
        label = "ByteDance Ark / Doubao",
        defaultBaseUrl = "https://ark.cn-beijing.volces.com/api/v3",
        defaultModel = "doubao-1-5-pro-32k",
        quickModels = listOf("doubao-1-5-pro-32k", "deepseek-r1", "deepseek-v3")
    ),
    TENCENT_HUNYUAN(
        id = "hunyuan",
        label = "Tencent Hunyuan",
        defaultBaseUrl = "https://api.hunyuan.cloud.tencent.com/v1",
        defaultModel = "hunyuan-turbo",
        quickModels = listOf("hunyuan-turbo", "hunyuan-lite", "hunyuan-t1")
    ),
    INCEPTION(
        id = "inception",
        label = "Inception / Mercury",
        defaultBaseUrl = "https://api.inceptionlabs.ai/v1",
        defaultModel = "mercury-coder-small",
        quickModels = listOf("mercury-coder-small", "mercury-coder")
    ),
    AZURE_OPENAI(
        id = "azure",
        label = "Azure AI / OpenAI",
        defaultBaseUrl = "https://YOUR-RESOURCE.openai.azure.com/openai/v1",
        defaultModel = "gpt-4o",
        quickModels = listOf("gpt-4o", "gpt-4o-mini", "o4-mini")
    ),
    POLLINATIONS(
        id = "pollinations",
        label = "Pollinations AI (Free)",
        defaultBaseUrl = "https://text.pollinations.ai/openai",
        defaultModel = "openai",
        quickModels = listOf("openai", "openai-large", "deepseek", "deepseek-reasoning", "mistral", "qwen-coder"),
        requiresApiKey = false,
        freeApiKeyUrl = "https://text.pollinations.ai",
        freeTierNote = "No API key required — works immediately!"
    ),
    OLLAMA_LOCAL(
        id = "ollama",
        label = "Ollama (Local)",
        defaultBaseUrl = "http://localhost:11434/v1",
        defaultModel = "llama3.2",
        quickModels = listOf("llama3.2", "mistral", "deepseek-r1", "qwen2.5"),
        requiresApiKey = false
    ),
    LM_STUDIO_LOCAL(
        id = "lmstudio",
        label = "LM Studio (Local)",
        defaultBaseUrl = "http://localhost:1234/v1",
        defaultModel = "local-model",
        quickModels = listOf("local-model"),
        requiresApiKey = false
    ),
    JAN_LOCAL(
        id = "jan",
        label = "Jan (Local)",
        defaultBaseUrl = "http://localhost:1337/v1",
        defaultModel = "llama3.2-3b-instruct",
        quickModels = listOf("llama3.2-3b-instruct", "mistral-ins-7b-q4"),
        requiresApiKey = false
    ),
    VLLM_LOCAL(
        id = "vllm",
        label = "vLLM (Local)",
        defaultBaseUrl = "http://localhost:8000/v1",
        defaultModel = "default",
        quickModels = listOf("default"),
        requiresApiKey = false
    ),
    LOCAL_AI(
        id = "localai",
        label = "LocalAI",
        defaultBaseUrl = "http://localhost:8080/v1",
        defaultModel = "gpt-4",
        quickModels = listOf("gpt-4"),
        requiresApiKey = false
    ),
    NANOGPT(
        id = "nanogpt",
        label = "NanoGPT",
        defaultBaseUrl = "https://api.nano-gpt.com/api/v1",
        defaultModel = "gpt-4o-mini",
        quickModels = listOf("gpt-4o-mini", "chatgpt-4o-latest", "deepseek-chat", "deepseek-reasoner")
    ),
    AIMLAPI(
        id = "aimlapi",
        label = "AIMLAPI (AI/ML API)",
        defaultBaseUrl = "https://api.aimlapi.com/v1",
        defaultModel = "gpt-4o-mini",
        quickModels = listOf("gpt-4o-mini", "gpt-4o", "deepseek/deepseek-r1", "claude-3-7-sonnet-20250219"),
        freeApiKeyUrl = "https://aimlapi.com/app/keys",
        freeTierNote = "Free sandbox/trial tier for multi-model access"
    ),
    OPENCODE_ZEN(
        id = "opencode_zen",
        label = "OpenCode Zen",
        defaultBaseUrl = "https://opencode.ai/zen/v1",
        defaultModel = "claude-3-5-sonnet",
        quickModels = listOf("claude-3-5-sonnet", "gpt-4o", "deepseek-chat")
    ),
    SYNTHETIC(
        id = "synthetic",
        label = "Synthetic AI",
        defaultBaseUrl = "https://api.synthetic.new/openai/v1",
        defaultModel = "hf:deepseek-ai/DeepSeek-V3",
        quickModels = listOf("hf:deepseek-ai/DeepSeek-V3", "hf:deepseek-ai/DeepSeek-R1")
    ),
    Z_AI(
        id = "zai",
        label = "Z.AI (GLM Global)",
        defaultBaseUrl = "https://api.z.ai/api/paas/v4",
        defaultModel = "glm-4.5",
        quickModels = listOf("glm-4.5", "glm-4.5-air", "glm-4-plus"),
        freeApiKeyUrl = "https://z.ai/model-api",
        freeTierNote = "Free GLM-Flash models & trial tokens"
    ),
    KLUSTER_AI(
        id = "kluster",
        label = "Kluster.ai",
        defaultBaseUrl = "https://api.kluster.ai/v1",
        defaultModel = "klusterai/Meta-Llama-3.3-70B-Instruct-Turbo",
        quickModels = listOf("klusterai/Meta-Llama-3.3-70B-Instruct-Turbo", "deepseek-ai/DeepSeek-R1")
    ),
    AKASH_ML(
        id = "akash",
        label = "AkashChat API",
        defaultBaseUrl = "https://chatapi.akash.network/api/v1",
        defaultModel = "Meta-Llama-3-3-70B-Instruct",
        quickModels = listOf("Meta-Llama-3-3-70B-Instruct", "DeepSeek-R1")
    ),
    RELAY_ROUTER(
        id = "relayrouter",
        label = "RelayRouter",
        defaultBaseUrl = "https://relayrouter.io/v1",
        defaultModel = "gpt-4o-mini",
        quickModels = listOf("gpt-4o-mini", "claude-3-7-sonnet", "deepseek-chat")
    ),
    MODELSCOPE(
        id = "modelscope",
        label = "ModelScope (Alibaba)",
        defaultBaseUrl = "https://api-inference.modelscope.cn/v1",
        defaultModel = "Qwen/Qwen2.5-72B-Instruct",
        quickModels = listOf("Qwen/Qwen2.5-72B-Instruct", "deepseek-ai/DeepSeek-V3", "deepseek-ai/DeepSeek-R1"),
        freeApiKeyUrl = "https://www.modelscope.cn/my/myaccesstoken",
        freeTierNote = "2,000 free API-Inference calls/day"
    ),
    ZENMUX(
        id = "zenmux",
        label = "ZenMux",
        defaultBaseUrl = "https://zenmux.ai/api/v1",
        defaultModel = "openai/gpt-4o-mini",
        quickModels = listOf("openai/gpt-4o-mini", "anthropic/claude-3.7-sonnet", "deepseek/deepseek-chat")
    ),
    PORTKEY(
        id = "portkey",
        label = "Portkey AI",
        defaultBaseUrl = "https://api.portkey.ai/v1",
        defaultModel = "gpt-4o-mini",
        quickModels = listOf("gpt-4o-mini", "gpt-4o")
    ),
    ARLIAI(
        id = "arliai",
        label = "ArliAI",
        defaultBaseUrl = "https://api.arliai.com/v1",
        defaultModel = "Mistral-Nemo-12B-Instruct-2407",
        quickModels = listOf("Mistral-Nemo-12B-Instruct-2407", "Llama-3.3-70B-Instruct")
    ),
    INFERMATIC(
        id = "infermatic",
        label = "Infermatic AI",
        defaultBaseUrl = "https://api.totalgpt.ai/v1",
        defaultModel = "Meta-Llama-3.3-70B-Instruct",
        quickModels = listOf("Meta-Llama-3.3-70B-Instruct", "Mistral-Small-24B-Instruct-2501")
    ),
    ELECTRONHUB(
        id = "electronhub",
        label = "ElectronHub",
        defaultBaseUrl = "https://api.electronhub.ai/v1",
        defaultModel = "gpt-4o-mini",
        quickModels = listOf("gpt-4o-mini", "claude-3-7-sonnet", "deepseek-r1"),
        freeApiKeyUrl = "https://app.electronhub.ai",
        freeTierNote = "Free plan with weekly recurring credits"
    ),
    LITELLM_LOCAL(
        id = "litellm",
        label = "LiteLLM Proxy",
        defaultBaseUrl = "http://localhost:4000/v1",
        defaultModel = "gpt-4o-mini",
        quickModels = listOf("gpt-4o-mini", "claude-3-7-sonnet"),
        requiresApiKey = false
    ),
    GEMINI_KEY(
        id = "gemini",
        label = "Gemini API (Key)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        quickModels = listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.5-flash-lite"),
        freeApiKeyUrl = "https://aistudio.google.com/apikey",
        freeTierNote = "Free Gemini Flash & Pro quota (no card)"
    ),
    CUSTOM(
        id = "custom",
        label = "Custom URL (Any API)",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        quickModels = emptyList()
    );

    companion object {
        fun fromId(id: String?): CustomApiProvider =
            entries.firstOrNull { it.id == id } ?: OPENAI
    }
}

data class AiConfigState(
    val customProvider: CustomApiProvider = CustomApiProvider.OPENAI,
    val customApiKey: String = "",
    val customModelId: String = CustomApiProvider.OPENAI.defaultModel,
    val customBaseUrl: String = CustomApiProvider.OPENAI.defaultBaseUrl,
    val thinkingLevel: AiThinkingLevel = AiThinkingLevel.MEDIUM
)

data class AiAttachment(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val sizeBytes: Long = 0L,
    val base64Data: String? = null,
    val extractedText: String? = null
)

data class AiMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val modelLabel: String = "",
    val thinkingText: String = "",
    val attachmentNames: List<String> = emptyList(),
    val isError: Boolean = false
)

data class AiChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<AiMessage> = emptyList()
)

data class AiResponse(
    val text: String,
    val modelLabel: String,
    val thinkingText: String = ""
)

data class ModelFetchResult(
    val models: List<String>,
    val fromNetwork: Boolean,
    val errorMessage: String? = null
)

interface AiRepository {
    suspend fun askPageAssistant(
        config: AiConfigState,
        title: String,
        url: String,
        pageText: String,
        history: List<AiMessage>,
        prompt: String,
        attachments: List<AiAttachment> = emptyList(),
        includePageContext: Boolean = true,
        onStreamChunk: (String) -> Unit
    ): AiResponse

    suspend fun fetchAvailableModels(config: AiConfigState): ModelFetchResult
}

object AiAttachmentHelper {
    private const val MAX_IMAGE_DIM = 1280
    private const val MAX_FILE_READ_BYTES = 256 * 1024
    private const val MAX_PDF_BASE64_BYTES = 4 * 1024 * 1024
    private const val MAX_TEXT_CHARS = 24_000

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "json", "csv", "tsv", "xml", "html", "htm",
        "css", "js", "ts", "jsx", "tsx", "kt", "kts", "java", "py", "rb",
        "go", "rs", "c", "cpp", "h", "hpp", "cs", "php", "sh", "bash",
        "yaml", "yml", "toml", "ini", "cfg", "conf", "log", "sql", "gradle", "properties"
    )

    suspend fun prepareAttachment(context: Context, uri: Uri): AiAttachment? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
        var sizeBytes = 0L

        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        val n = c.getString(nameIdx)
                        if (!n.isNullOrBlank()) displayName = n
                    }
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) {
                        sizeBytes = c.getLong(sizeIdx)
                    }
                }
            }
        } catch (_: Exception) {
        }

        val rawMime = resolver.getType(uri).orEmpty().lowercase(Locale.US)
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        val mimeType = when {
            rawMime.isNotBlank() -> rawMime
            ext in setOf("jpg", "jpeg") -> "image/jpeg"
            ext == "png" -> "image/png"
            ext == "webp" -> "image/webp"
            ext == "gif" -> "image/gif"
            ext == "pdf" -> "application/pdf"
            ext in TEXT_EXTENSIONS -> "text/plain"
            else -> "application/octet-stream"
        }

        val isImage = mimeType.startsWith("image/")
        if (isImage) {
            return@withContext decodeAndCompressImage(resolver, uri, displayName, sizeBytes)
        }

        val isPdf = mimeType == "application/pdf" || ext == "pdf"
        val isLikelyText = mimeType.startsWith("text/") ||
            mimeType.contains("json") ||
            mimeType.contains("xml") ||
            mimeType.contains("javascript") ||
            mimeType.contains("csv") ||
            ext in TEXT_EXTENSIONS

        return@withContext try {
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val limit = if (isPdf) MAX_PDF_BASE64_BYTES else MAX_FILE_READ_BYTES
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (total < limit) {
                    val read = input.read(chunk, 0, minOf(chunk.size, limit - total))
                    if (read <= 0) break
                    buffer.write(chunk, 0, read)
                    total += read
                }
                buffer.toByteArray()
            } ?: return@withContext null

            if (sizeBytes <= 0L) sizeBytes = bytes.size.toLong()

            if (isPdf) {
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val asciiText = extractPrintableText(bytes).take(6000)
                AiAttachment(
                    uriString = uri.toString(),
                    displayName = displayName,
                    mimeType = "application/pdf",
                    isImage = false,
                    sizeBytes = sizeBytes,
                    base64Data = b64,
                    extractedText = asciiText.ifBlank { "[PDF document attached: $displayName (${formatBytesShort(sizeBytes)})]" }
                )
            } else if (isLikelyText || isMostlyUtf8Text(bytes)) {
                val decoded = String(bytes, Charsets.UTF_8).take(MAX_TEXT_CHARS)
                AiAttachment(
                    uriString = uri.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    isImage = false,
                    sizeBytes = sizeBytes,
                    extractedText = decoded
                )
            } else {
                AiAttachment(
                    uriString = uri.toString(),
                    displayName = displayName,
                    mimeType = mimeType,
                    isImage = false,
                    sizeBytes = sizeBytes,
                    extractedText = "[Attached binary file: $displayName · Type: $mimeType · Size: ${formatBytesShort(sizeBytes)}]"
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read file attachment: ${e.message}")
            null
        }
    }

    private fun decodeAndCompressImage(
        resolver: android.content.ContentResolver,
        uri: Uri,
        displayName: String,
        initialSize: Long
    ): AiAttachment? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

            var sampleSize = 1
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            if (maxDim > MAX_IMAGE_DIM) {
                while ((maxDim / sampleSize) > MAX_IMAGE_DIM * 2) {
                    sampleSize *= 2
                }
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null

            val scaled = if (max(decoded.width, decoded.height) > MAX_IMAGE_DIM) {
                val ratio = MAX_IMAGE_DIM.toFloat() / max(decoded.width, decoded.height).toFloat()
                val targetW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                val targetH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            scaled.recycle()
            val jpegBytes = baos.toByteArray()
            val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)

            AiAttachment(
                uriString = uri.toString(),
                displayName = displayName,
                mimeType = "image/jpeg",
                isImage = true,
                sizeBytes = if (initialSize > 0L) initialSize else jpegBytes.size.toLong(),
                base64Data = b64
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode image attachment: ${e.message}")
            null
        }
    }

    private fun isMostlyUtf8Text(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val checkLen = minOf(bytes.size, 1024)
        var nullCount = 0
        for (i in 0 until checkLen) {
            if (bytes[i].toInt() == 0) nullCount++
        }
        return nullCount == 0
    }

    private fun extractPrintableText(bytes: ByteArray): String {
        val sb = StringBuilder()
        var current = StringBuilder()
        val limit = minOf(bytes.size, 512 * 1024)
        for (i in 0 until limit) {
            val c = bytes[i].toInt() and 0xFF
            if (c in 32..126 || c == 10 || c == 13 || c == 9) {
                current.append(c.toChar())
            } else {
                if (current.length >= 16) {
                    sb.append(current).append('\n')
                }
                current = StringBuilder()
            }
        }
        if (current.length >= 16) sb.append(current)
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    fun formatBytesShort(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        }
    }
}

class HyperAiRepository : AiRepository {

    private val baseSystemPrompt =
        "You are Hyper AI, a fast, helpful web page & research assistant built into Hyper. " +
            "Use the provided webpage context and attached files/photos when relevant, keep answers well-structured and accurate, " +
            "and answer general knowledge or coding questions directly."

    private fun systemPromptFor(thinkingLevel: AiThinkingLevel): String = when (thinkingLevel) {
        AiThinkingLevel.OFF -> "$baseSystemPrompt Be concise and direct."
        AiThinkingLevel.LOW -> baseSystemPrompt
        AiThinkingLevel.MEDIUM -> "$baseSystemPrompt Think through the problem step by step before giving a clear answer."
        AiThinkingLevel.HIGH -> "$baseSystemPrompt Perform deep, thorough analytical reasoning, check edge cases, and provide a comprehensive, structured answer."
    }

    override suspend fun fetchAvailableModels(config: AiConfigState): ModelFetchResult =
        withContext(Dispatchers.IO) {
            val provider = config.customProvider
            val apiKey = config.customApiKey.trim()
            val baseUrl = config.customBaseUrl.trim().ifEmpty { provider.defaultBaseUrl }.trimEnd('/')

            if (provider.requiresApiKey && apiKey.isEmpty() &&
                provider != CustomApiProvider.OPENROUTER &&
                provider != CustomApiProvider.KILO_GATEWAY
            ) {
                return@withContext ModelFetchResult(
                    models = provider.quickModels,
                    fromNetwork = false,
                    errorMessage = "Enter API key to load live models"
                )
            }

            try {
                val fetched = when (provider) {
                    CustomApiProvider.GEMINI_KEY -> fetchGeminiModels(apiKey)
                    CustomApiProvider.ANTHROPIC -> fetchAnthropicModels(baseUrl, apiKey)
                    CustomApiProvider.COHERE -> fetchCohereModels(apiKey)
                    CustomApiProvider.OLLAMA_LOCAL -> fetchOllamaModels(baseUrl, apiKey)
                    else -> fetchOpenAiModels(baseUrl, apiKey)
                }

                val merged = (fetched + provider.quickModels).distinct()
                if (fetched.isEmpty()) {
                    ModelFetchResult(
                        models = provider.quickModels,
                        fromNetwork = false,
                        errorMessage = if (provider.quickModels.isEmpty()) "No models returned by endpoint" else null
                    )
                } else {
                    ModelFetchResult(models = merged, fromNetwork = true)
                }
            } catch (e: Exception) {
                Log.w(TAG, "fetchAvailableModels failed for ${provider.id}: ${e.message}")
                ModelFetchResult(
                    models = provider.quickModels,
                    fromNetwork = false,
                    errorMessage = e.localizedMessage ?: "Failed to load models"
                )
            }
        }

    private fun fetchOpenAiModels(baseUrl: String, apiKey: String): List<String> {
        val cleaned = baseUrl.removeSuffix("/chat/completions").trimEnd('/')
        val endpoint = if (cleaned.endsWith("/models")) cleaned else "$cleaned/models"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            if (apiKey.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
            setRequestProperty("HTTP-Referer", "https://github.com/drakonaethernus-cyber/hyper-")
            setRequestProperty("X-Title", "Hyper")
        }
        return try {
            val code = conn.responseCode
            val raw = readStream(conn, code in 200..299)
            if (code !in 200..299) {
                throw IllegalStateException(parseApiError("Models ($code)", raw))
            }
            parseModelIds(raw)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchAnthropicModels(baseUrl: String, apiKey: String): List<String> {
        val cleaned = baseUrl.removeSuffix("/messages").trimEnd('/')
        val endpoint = "$cleaned/models?limit=100"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
        }
        return try {
            val code = conn.responseCode
            val raw = readStream(conn, code in 200..299)
            if (code !in 200..299) {
                throw IllegalStateException(parseApiError("Anthropic Models ($code)", raw))
            }
            parseModelIds(raw)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchCohereModels(apiKey: String): List<String> {
        val conn = (URL("https://api.cohere.com/v1/models").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        return try {
            val code = conn.responseCode
            val raw = readStream(conn, code in 200..299)
            if (code !in 200..299) {
                throw IllegalStateException(parseApiError("Cohere Models ($code)", raw))
            }
            val json = JSONObject(raw)
            val arr = json.optJSONArray("models") ?: return emptyList()
            val out = ArrayList<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "")
                if (name.isNotBlank()) out.add(name)
            }
            out
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchGeminiModels(apiKey: String): List<String> {
        val encKey = URLEncoder.encode(apiKey, "UTF-8")
        val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models?key=$encKey").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        return try {
            val code = conn.responseCode
            val raw = readStream(conn, code in 200..299)
            if (code !in 200..299) {
                throw IllegalStateException(parseApiError("Gemini Models ($code)", raw))
            }
            val json = JSONObject(raw)
            val arr = json.optJSONArray("models") ?: return emptyList()
            val out = ArrayList<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val methods = obj.optJSONArray("supportedGenerationMethods")
                var supportsChat = methods == null
                if (methods != null) {
                    for (j in 0 until methods.length()) {
                        if (methods.optString(j) == "generateContent") {
                            supportsChat = true
                            break
                        }
                    }
                }
                if (supportsChat) {
                    val id = obj.optString("name", "").removePrefix("models/")
                    if (id.isNotBlank()) out.add(id)
                }
            }
            out
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchOllamaModels(baseUrl: String, apiKey: String): List<String> {
        try {
            val openAiIds = fetchOpenAiModels(baseUrl, apiKey)
            if (openAiIds.isNotEmpty()) return openAiIds
        } catch (_: Exception) {
        }
        val rootUrl = baseUrl.removeSuffix("/v1").trimEnd('/')
        val conn = (URL("$rootUrl/api/tags").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
        }
        return try {
            val code = conn.responseCode
            val raw = readStream(conn, code in 200..299)
            if (code !in 200..299) return emptyList()
            val json = JSONObject(raw)
            val arr = json.optJSONArray("models") ?: return emptyList()
            val out = ArrayList<String>()
            for (i in 0 until arr.length()) {
                val name = arr.optJSONObject(i)?.optString("name", "").orEmpty()
                if (name.isNotBlank()) out.add(name)
            }
            out
        } finally {
            conn.disconnect()
        }
    }

    private fun parseModelIds(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val arr: JSONArray? = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("data") ?: obj.optJSONArray("models")
        }
        if (arr == null) return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            val id = when (item) {
                is String -> item
                is JSONObject -> item.optString("id", "").ifBlank {
                    item.optString("name", "").ifBlank { item.optString("slug", "") }
                }
                else -> ""
            }
            if (id.isNotBlank()) out.add(id)
        }
        return out.sortedWith(compareBy({ it.contains("embedding", true) || it.contains("whisper", true) || it.contains("tts", true) }, { it }))
    }

    override suspend fun askPageAssistant(
        config: AiConfigState,
        title: String,
        url: String,
        pageText: String,
        history: List<AiMessage>,
        prompt: String,
        attachments: List<AiAttachment>,
        includePageContext: Boolean,
        onStreamChunk: (String) -> Unit
    ): AiResponse {
        val cleanedPage = if (includePageContext) {
            pageText.replace(Regex("\\s+"), " ").trim().take(6500)
        } else {
            ""
        }
        val textPayload = buildUserPromptWithContext(title, url, cleanedPage, attachments, prompt, includePageContext)
        val recentHistory = history
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(10)

        return askViaApi(
            config = config,
            history = recentHistory,
            userTextPayload = textPayload,
            attachments = attachments
        )
    }

    private fun buildUserPromptWithContext(
        title: String,
        url: String,
        cleanedPage: String,
        attachments: List<AiAttachment>,
        prompt: String,
        includePageContext: Boolean
    ): String {
        val hasUrl = includePageContext && (url.startsWith("http://") || url.startsWith("https://"))
        val fileAttachments = attachments.filter { !it.isImage && !it.extractedText.isNullOrBlank() }

        if (!hasUrl && cleanedPage.isEmpty() && fileAttachments.isEmpty()) return prompt

        return buildString {
            if (hasUrl || cleanedPage.isNotEmpty()) {
                appendLine("[Active Browser Page Context]")
                if (title.isNotBlank()) appendLine("Title: $title")
                if (hasUrl) appendLine("URL: $url")
                if (cleanedPage.isNotEmpty()) {
                    appendLine("Excerpt:")
                    appendLine(cleanedPage)
                }
                appendLine("[End Page Context]")
                appendLine()
            }
            fileAttachments.forEach { file ->
                appendLine("[Attached File: ${file.displayName} (${file.mimeType})]")
                appendLine(file.extractedText.orEmpty())
                appendLine("[End File]")
                appendLine()
            }
            append(prompt)
        }
    }

    private suspend fun askViaApi(
        config: AiConfigState,
        history: List<AiMessage>,
        userTextPayload: String,
        attachments: List<AiAttachment>
    ): AiResponse = withContext(Dispatchers.IO) {
        val apiKey = config.customApiKey.trim()
        if (config.customProvider.requiresApiKey) {
            require(apiKey.isNotEmpty()) { "Enter your API key first." }
        }

        val modelId = config.customModelId.trim().ifEmpty { config.customProvider.defaultModel }
        require(modelId.isNotEmpty()) { "Select or enter a valid model name." }

        val effectiveSystem = systemPromptFor(config.thinkingLevel)

        when (config.customProvider) {
            CustomApiProvider.GEMINI_KEY -> callGeminiRest(
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = effectiveSystem,
                thinkingLevel = config.thinkingLevel,
                history = history,
                userPayload = userTextPayload,
                attachments = attachments
            )
            CustomApiProvider.ANTHROPIC -> {
                val baseUrl = config.customBaseUrl.trim().ifEmpty { config.customProvider.defaultBaseUrl }
                callAnthropicRest(
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    modelId = modelId,
                    systemPrompt = effectiveSystem,
                    thinkingLevel = config.thinkingLevel,
                    history = history,
                    userPayload = userTextPayload,
                    attachments = attachments
                )
            }
            else -> {
                val baseUrl = config.customBaseUrl.trim().ifEmpty { config.customProvider.defaultBaseUrl }
                require(baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
                    "Enter a valid API base URL starting with https:// or http://"
                }
                callOpenAiCompatible(
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    modelId = modelId,
                    systemPrompt = effectiveSystem,
                    thinkingLevel = config.thinkingLevel,
                    history = history,
                    userPayload = userTextPayload,
                    attachments = attachments
                )
            }
        }
    }

    private fun callGeminiRest(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        thinkingLevel: AiThinkingLevel,
        history: List<AiMessage>,
        userPayload: String,
        attachments: List<AiAttachment>,
        includeThinkingConfig: Boolean = true
    ): AiResponse {
        val encodedModel = URLEncoder.encode(modelId, "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent"

        val userParts = JSONArray().apply {
            attachments.forEach { att ->
                val b64 = att.base64Data
                if ((att.isImage || att.mimeType == "application/pdf") && !b64.isNullOrBlank()) {
                    put(JSONObject().apply {
                        put("inlineData", JSONObject().apply {
                            put("mimeType", att.mimeType)
                            put("data", b64)
                        })
                    })
                }
            }
            put(JSONObject().put("text", userPayload))
        }

        val contents = JSONArray().apply {
            history.forEach { msg ->
                put(JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("parts", userParts)
            })
        }

        val body = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", contents)
            if (includeThinkingConfig && supportsGeminiThinking(modelId)) {
                put("generationConfig", JSONObject().apply {
                    put("thinkingConfig", JSONObject().apply {
                        put("thinkingBudget", thinkingLevel.tokenBudget)
                    })
                })
            }
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }
            val code = conn.responseCode
            val raw = readStream(conn, code in 200..299)
            if (code == 400 && includeThinkingConfig && raw.contains("thinking", ignoreCase = true)) {
                conn.disconnect()
                return callGeminiRest(
                    apiKey, modelId, systemPrompt, thinkingLevel, history, userPayload, attachments,
                    includeThinkingConfig = false
                )
            }
            if (code !in 200..299) {
                throw IllegalStateException(parseApiError("Gemini API ($code)", raw))
            }
            val json = JSONObject(raw)
            val parts = json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
            val text = StringBuilder()
            val thought = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val partObj = parts.optJSONObject(i) ?: continue
                    val partText = partObj.optString("text", "")
                    if (partText.isNotEmpty()) {
                        if (partObj.optBoolean("thought", false)) {
                            thought.append(partText)
                        } else {
                            text.append(partText)
                        }
                    }
                }
            }
            val finalText = text.toString().trim()
            if (finalText.isEmpty()) {
                throw IllegalStateException("Gemini API returned an empty response.")
            }
            AiResponse(text = finalText, modelLabel = modelId, thinkingText = thought.toString().trim())
        } finally {
            conn.disconnect()
        }
    }

    private fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        thinkingLevel: AiThinkingLevel,
        history: List<AiMessage>,
        userPayload: String,
        attachments: List<AiAttachment>,
        includeReasoningEffort: Boolean = true
    ): AiResponse {
        val trimmedBase = baseUrl.trimEnd('/')
        val endpoint = if (trimmedBase.endsWith("/chat/completions")) {
            trimmedBase
        } else {
            "$trimmedBase/chat/completions"
        }

        val imageAttachments = attachments.filter { it.isImage && !it.base64Data.isNullOrBlank() }

        val userContent: Any = if (imageAttachments.isEmpty()) {
            userPayload
        } else {
            JSONArray().apply {
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", userPayload)
                })
                imageAttachments.forEach { img ->
                    put(JSONObject().apply {
                        put("type", "image_url")
                        put("image_url", JSONObject().apply {
                            put("url", "data:${img.mimeType};base64,${img.base64Data}")
                        })
                    })
                }
            }
        }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.forEach { msg ->
                put(JSONObject().put("role", if (msg.isUser) "user" else "assistant").put("content", msg.text))
            }
            put(JSONObject().put("role", "user").put("content", userContent))
        }

        val body = JSONObject().apply {
            put("model", modelId)
            put("messages", messages)
            if (includeReasoningEffort && thinkingLevel != AiThinkingLevel.OFF && supportsOpenAiReasoning(modelId)) {
                put("reasoning_effort", thinkingLevel.openAiEffort)
            }
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            if (apiKey.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
            setRequestProperty("HTTP-Referer", "https://github.com/drakonaethernus-cyber/hyper-")
            setRequestProperty("X-Title", "Hyper")
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }
            val code = conn.responseCode
            val raw = readStream(conn, code in 200..299)
            if (code == 400 && includeReasoningEffort && raw.contains("reasoning_effort", ignoreCase = true)) {
                conn.disconnect()
                return callOpenAiCompatible(
                    baseUrl, apiKey, modelId, systemPrompt, thinkingLevel, history, userPayload, attachments,
                    includeReasoningEffort = false
                )
            }
            if (code !in 200..299) {
                throw IllegalStateException(parseApiError("API ($code)", raw))
            }
            val json = JSONObject(raw)
            val messageObj = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
            val reasoning = messageObj?.optString("reasoning_content", "").orEmpty()
                .ifBlank { messageObj?.optString("reasoning", "").orEmpty() }
                .trim()
            val rawContent = messageObj?.opt("content")
            val text = when (rawContent) {
                is String -> rawContent.trim()
                is JSONArray -> buildString {
                    for (i in 0 until rawContent.length()) {
                        val part = rawContent.optJSONObject(i)
                        val t = part?.optString("text", "").orEmpty()
                        if (t.isNotEmpty()) append(t)
                    }
                }.trim()
                else -> ""
            }
            if (text.isEmpty()) {
                throw IllegalStateException("API returned an empty response.")
            }
            AiResponse(text = text, modelLabel = modelId, thinkingText = reasoning)
        } finally {
            conn.disconnect()
        }
    }

    private fun callAnthropicRest(
        baseUrl: String,
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        thinkingLevel: AiThinkingLevel,
        history: List<AiMessage>,
        userPayload: String,
        attachments: List<AiAttachment>,
        includeThinking: Boolean = true
    ): AiResponse {
        val trimmedBase = baseUrl.trimEnd('/')
        val endpoint = if (trimmedBase.endsWith("/messages")) trimmedBase else "$trimmedBase/messages"

        val useThinking = includeThinking && thinkingLevel != AiThinkingLevel.OFF && supportsAnthropicThinking(modelId)
        val budgetTokens = thinkingLevel.tokenBudget.coerceAtLeast(1024)

        val mediaAttachments = attachments.filter { (it.isImage || it.mimeType == "application/pdf") && !it.base64Data.isNullOrBlank() }
        val userContent: Any = if (mediaAttachments.isEmpty()) {
            userPayload
        } else {
            JSONArray().apply {
                mediaAttachments.forEach { att ->
                    if (att.isImage) {
                        put(JSONObject().apply {
                            put("type", "image")
                            put("source", JSONObject().apply {
                                put("type", "base64")
                                put("media_type", att.mimeType)
                                put("data", att.base64Data)
                            })
                        })
                    } else if (att.mimeType == "application/pdf") {
                        put(JSONObject().apply {
                            put("type", "document")
                            put("source", JSONObject().apply {
                                put("type", "base64")
                                put("media_type", "application/pdf")
                                put("data", att.base64Data)
                            })
                        })
                    }
                }
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", userPayload)
                })
            }
        }

        val messages = JSONArray().apply {
            history.forEach { msg ->
                put(JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "assistant")
                    put("content", msg.text)
                })
            }
            put(JSONObject().apply {
                put("role", "user")
                put("content", userContent)
            })
        }
        val body = JSONObject().apply {
            put("model", modelId)
            put("max_tokens", if (useThinking) budgetTokens + 4096 else 4096)
            put("system", systemPrompt)
            put("messages", messages)
            if (useThinking) {
                put("thinking", JSONObject().apply {
                    put("type", "enabled")
                    put("budget_tokens", budgetTokens)
                })
            }
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 25_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }
            val code = conn.responseCode
            val raw = readStream(conn, code in 200..299)
            if (code == 400 && useThinking && raw.contains("thinking", ignoreCase = true)) {
                conn.disconnect()
                return callAnthropicRest(
                    baseUrl, apiKey, modelId, systemPrompt, thinkingLevel, history, userPayload, attachments,
                    includeThinking = false
                )
            }
            if (code !in 200..299) {
                throw IllegalStateException(parseApiError("Anthropic API ($code)", raw))
            }
            val json = JSONObject(raw)
            val contentArr = json.optJSONArray("content")
            val text = StringBuilder()
            val thought = StringBuilder()
            if (contentArr != null) {
                for (i in 0 until contentArr.length()) {
                    val part = contentArr.optJSONObject(i) ?: continue
                    when (part.optString("type")) {
                        "thinking" -> thought.append(part.optString("thinking", ""))
                        "text" -> text.append(part.optString("text", ""))
                    }
                }
            }
            val finalText = text.toString().trim()
            if (finalText.isEmpty()) {
                throw IllegalStateException("Anthropic API returned an empty response.")
            }
            AiResponse(text = finalText, modelLabel = modelId, thinkingText = thought.toString().trim())
        } finally {
            conn.disconnect()
        }
    }

    private fun supportsOpenAiReasoning(modelId: String): Boolean {
        val m = modelId.lowercase(Locale.US)
        return m.startsWith("o1") ||
            m.startsWith("o3") ||
            m.startsWith("o4") ||
            m.contains("/o1") ||
            m.contains("/o3") ||
            m.contains("/o4") ||
            m.contains("gpt-5") ||
            m.contains("reasoner") ||
            m.contains("qwq") ||
            m.contains("thinking")
    }

    private fun supportsAnthropicThinking(modelId: String): Boolean {
        val m = modelId.lowercase(Locale.US)
        return "3-7" in m || "3.7" in m || "-4" in m || "4-" in m
    }

    private fun supportsGeminiThinking(modelId: String): Boolean {
        val m = modelId.lowercase(Locale.US)
        return "2.5" in m || "3." in m || "thinking" in m || "4" in m
    }

    private fun readStream(conn: HttpURLConnection, ok: Boolean): String {
        val stream = (if (ok) conn.inputStream else conn.errorStream) ?: return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            reader.readText()
        }
    }

    private fun parseApiError(prefix: String, raw: String): String {
        if (raw.isBlank()) return "$prefix failed."
        return try {
            val json = JSONObject(raw)
            val errObj = json.optJSONObject("error")
            val msg = errObj?.optString("message", "").orEmpty()
                .ifBlank { json.optString("message", "") }
                .ifBlank { raw.take(240) }
            "$prefix: $msg"
        } catch (_: Exception) {
            "$prefix: ${raw.take(240)}"
        }
    }
}
