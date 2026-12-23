package com.ab0x.localmlsound.engine

import com.ab0x.localmlsound.data.tr

enum class Kind { TTS, STT, HELPER }
enum class Tier { FAST, BALANCED, BEST }
enum class Engine { PIPER, KOKORO, KITTEN, SUPERTONIC, POCKET, ZIPVOICE, WHISPER, MOONSHINE, NEMO, STREAM, OMNI, MEDIAPIPE, OPENVOICE, CATT }

/** saveAs == null: an archive that gets unpacked. Otherwise a single file stored under that name. */
class Dl(val url: String, val bytes: Long, val saveAs: String? = null)

class Model(
    val id: String, val name: String, val kind: Kind, val engine: Engine, val tier: Tier, val langs: List<String>, val files: List<Dl>,
    /** Size of the network files once unpacked: roughly what they take in memory. */
    val ram: Long, val params: String, val arch: String, val license: String, val page: String,
    val quality: Int, val speed: Int, /** Word mistakes in our test, in percent. */ val errAr: Int?, val errEn: Int?, private val en: String, private val ar: String,
    /** espeak-ng voice for models that read sound symbols; null for models that read letters. */
    val phonemes: String? = null, val voices: List<String> = listOf("1"), val cloneNative: Boolean = false, val moreLangs: Int = 0,
    /** Arabic is read better when tashkeel is added first (measured for each model). */
    val likesTashkeel: Boolean = false, private val noteEn: String? = null, private val noteAr: String? = null,
) {
    val bytes = files.sumOf { it.bytes }
    val tested get() = listOfNotNull(errAr?.let { tr("Arabic", "عربي") + " $it%" }, errEn?.let { tr("English", "إنجليزي") + " $it%" }).joinToString(" · ")
    fun about() = tr(en, ar)
    fun note() = if (noteEn == null) null else tr(noteEn, noteAr ?: noteEn)
}

object Catalog {
    private val supertonic3 = Model("supertonic3", "Supertonic 3", Kind.TTS, Engine.SUPERTONIC, Tier.BALANCED, listOf("ar", "en"), listOf(
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/duration_predictor.int8.onnx", 3700147, "duration_predictor.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/text_encoder.int8.onnx", 36416150, "text_encoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/tts.json", 8253, "tts.json"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/unicode_indexer.bin", 262144, "unicode_indexer.bin"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/vector_estimator.int8.onnx", 78400833, "vector_estimator.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/vocoder.int8.onnx", 25991073, "vocoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/main/voice.bin", 517168, "voice.bin")),
        144508203, "", "Flow matching", "OpenRAIL-M", "https://huggingface.co/Supertone/supertonic-3", 5, 4, 0, 0,
        "The best place to start: clear Arabic and English from one model, 10 voices, 44.1 kHz sound. Reads Arabic well without tashkeel.",
        "أفضل بداية: عربية وإنجليزية واضحة من نموذج واحد، 10 أصوات، وصوت بمعدل 44.1 كيلوهرتز. يقرأ العربية جيدًا دون تشكيل.", voices = (1..5).map { "F$it" } + (1..5).map { "M$it" }, moreLangs = 29, noteEn = "The company behind it closed in 2026, so there will be no updates. The published model keeps working.", noteAr = "أُغلقت الشركة المطوّرة في 2026، فلن تصدر تحديثات، لكن النموذج المنشور يستمر في العمل.")
    private val piper_ar_kareem = Model("piper-ar-kareem", "Piper Kareem", Kind.TTS, Engine.PIPER, Tier.FAST, listOf("ar"), listOf(
        Dl("https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/ar_JO-kareem-medium.onnx", 63201421, "ar_JO-kareem-medium.onnx"),
        Dl("https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/tokens.txt", 954, "tokens.txt")),
        63201421, "16 M", "VITS", "MIT", "https://huggingface.co/rhasspy/piper-voices/tree/main/ar/ar_JO/kareem/medium", 3, 5, 3, null,
        "Very fast Arabic man's voice. Sounds a little robotic. Add tashkeel: reading mistakes fell from 23% to 3% in our test.",
        "صوت رجل عربي سريع جدًا، يبدو آليًا بعض الشيء. أضف التشكيل: انخفضت أخطاء القراءة من 23% إلى 3% في اختبارنا.", phonemes = "ar", likesTashkeel = true, noteEn = "Each Piper voice was trained on recordings with their own terms. Check the voice's model card before commercial use.", noteAr = "دُرّب كل صوت من Piper على تسجيلات لها شروطها الخاصة. راجع بطاقة النموذج قبل الاستخدام التجاري.")
    private val piper_ar_miro = Model("piper-ar-miro", "Piper Miro", Kind.TTS, Engine.PIPER, Tier.FAST, listOf("ar"), listOf(
        Dl("https://huggingface.co/csukuangfj/vits-piper-ar_JO-SA_miro_V2-high/resolve/main/ar_JO-SA_miro_V2-high.onnx", 63081581, "ar_JO-SA_miro_V2-high.onnx"),
        Dl("https://huggingface.co/csukuangfj/vits-piper-ar_JO-SA_miro_V2-high/resolve/main/tokens.txt", 970, "tokens.txt")),
        63081581, "16 M", "VITS", "-", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-SA_miro_V2-high", 3, 5, 3, null,
        "Another fast Arabic voice, with a different character from Kareem. Needs tashkeel to read well.",
        "صوت عربي سريع آخر بطابع مختلف عن كريم. يحتاج إلى التشكيل ليقرأ جيدًا.", phonemes = "ar", likesTashkeel = true, noteEn = "Each Piper voice was trained on recordings with their own terms. Check the voice's model card before commercial use.", noteAr = "دُرّب كل صوت من Piper على تسجيلات لها شروطها الخاصة. راجع بطاقة النموذج قبل الاستخدام التجاري.")
    private val nabra_ar = Model("nabra-ar", "Nabra 82M", Kind.TTS, Engine.KOKORO, Tier.BALANCED, listOf("ar"), listOf(
        Dl("https://huggingface.co/csukuangfj/nabra-82m-arabic-int8/resolve/main/model.int8.onnx", 83192213, "model.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/nabra-82m-arabic-int8/resolve/main/tokens.txt", 697, "tokens.txt"),
        Dl("https://huggingface.co/csukuangfj/nabra-82m-arabic-int8/resolve/main/voices.bin", 522240, "voices.bin")),
        83192213, "82 M", "StyleTTS 2 (Kokoro)", "Apache 2.0", "https://huggingface.co/oddadmix/Nabra-82M-v0.1", 4, 3, 9, null,
        "Kokoro retrained for formal Arabic. Smoother speech than Piper, slower to make.",
        "نموذج Kokoro أُعيد تدريبه على الفصحى. كلام أكثر سلاسة من Piper وأبطأ في التوليد.", phonemes = "ar", likesTashkeel = true)
    private val piper_en_lessac = Model("piper-en-lessac", "Piper Lessac", Kind.TTS, Engine.PIPER, Tier.FAST, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj/vits-piper-en_US-lessac-medium/resolve/main/en_US-lessac-medium.onnx", 63201425, "en_US-lessac-medium.onnx"),
        Dl("https://huggingface.co/csukuangfj/vits-piper-en_US-lessac-medium/resolve/main/tokens.txt", 921, "tokens.txt")),
        63201425, "16 M", "VITS", "MIT", "https://huggingface.co/rhasspy/piper-voices/tree/main/en/en_US/lessac/medium", 3, 5, null, 0,
        "Tiny, instant English voice. Good for long texts and quick tests.",
        "صوت إنجليزي صغير وفوري. مناسب للنصوص الطويلة والتجارب السريعة.", phonemes = "en-us", noteEn = "Each Piper voice was trained on recordings with their own terms. Check the voice's model card before commercial use.", noteAr = "دُرّب كل صوت من Piper على تسجيلات لها شروطها الخاصة. راجع بطاقة النموذج قبل الاستخدام التجاري.")
    private val piper_en_ryan = Model("piper-en-ryan", "Piper Ryan (high)", Kind.TTS, Engine.PIPER, Tier.BALANCED, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj/vits-piper-en_US-ryan-high/resolve/main/en_US-ryan-high.onnx", 120786923, "en_US-ryan-high.onnx"),
        Dl("https://huggingface.co/csukuangfj/vits-piper-en_US-ryan-high/resolve/main/tokens.txt", 763, "tokens.txt")),
        120786923, "30 M", "VITS", "MIT", "https://huggingface.co/rhasspy/piper-voices/tree/main/en/en_US/ryan/high", 4, 4, null, 0,
        "American man's voice from a larger Piper model, richer than Lessac.",
        "صوت رجل أمريكي من نموذج Piper أكبر، أغنى من Lessac.", phonemes = "en-us", noteEn = "Each Piper voice was trained on recordings with their own terms. Check the voice's model card before commercial use.", noteAr = "دُرّب كل صوت من Piper على تسجيلات لها شروطها الخاصة. راجع بطاقة النموذج قبل الاستخدام التجاري.")
    private val kitten_nano = Model("kitten-nano", "Kitten Nano 0.8", Kind.TTS, Engine.KITTEN, Tier.FAST, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj2/kitten-nano-en-v0_8-int8/resolve/main/model.int8.onnx", 24370878, "model.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/kitten-nano-en-v0_8-int8/resolve/main/tokens.txt", 1064, "tokens.txt"),
        Dl("https://huggingface.co/csukuangfj2/kitten-nano-en-v0_8-int8/resolve/main/voices.bin", 3276800, "voices.bin")),
        24370878, "15 M", "StyleTTS 2", "Apache 2.0", "https://huggingface.co/KittenML/kitten-tts-nano-0.8-int8", 3, 4, null, 0,
        "The smallest download here, with 8 expressive English voices.",
        "أصغر تحميل هنا، مع 8 أصوات إنجليزية معبّرة.", phonemes = "en-us", voices = (1..4).flatMap { listOf("M$it", "F$it") })
    private val kitten_mini = Model("kitten-mini", "Kitten Mini 0.8", Kind.TTS, Engine.KITTEN, Tier.BALANCED, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj2/kitten-mini-en-v0_8/resolve/main/model.onnx", 78268913, "model.onnx"),
        Dl("https://huggingface.co/csukuangfj2/kitten-mini-en-v0_8/resolve/main/tokens.txt", 1064, "tokens.txt"),
        Dl("https://huggingface.co/csukuangfj2/kitten-mini-en-v0_8/resolve/main/voices.bin", 3276800, "voices.bin")),
        78268913, "80 M", "StyleTTS 2", "Apache 2.0", "https://huggingface.co/KittenML/kitten-tts-mini-0.8", 4, 3, null, 2,
        "The larger Kitten: same 8 voices, more natural, about half the speed.",
        "النسخة الأكبر من Kitten: الأصوات الثمانية نفسها، أكثر طبيعية وبنصف السرعة تقريبًا.", phonemes = "en-us", voices = (1..4).flatMap { listOf("M$it", "F$it") })
    private val kokoro_gpu = Model("kokoro-gpu", "Kokoro 82M (GPU)", Kind.TTS, Engine.MEDIAPIPE, Tier.BALANCED, listOf("en"), listOf(
        Dl("https://huggingface.co/litert-community/Kokoro-82M/resolve/main/kokoro_int8_gpu_fp16.litertlm", 294750530, "model.litertlm")),
        294750530, "82 M", "StyleTTS 2 on LiteRT", "Apache 2.0", "https://huggingface.co/litert-community/Kokoro-82M", 5, 3, null, null,
        "The same natural voices as Kokoro, with the heaviest part running on the phone's graphics chip through Google MediaPipe. Compare its speed with the CPU version.",
        "أصوات Kokoro الطبيعية نفسها، مع تشغيل أثقل جزء على معالج الرسوميات في الهاتف عبر Google MediaPipe. قارن سرعته بنسخة المعالج المركزي.", voices = listOf("Alloy", "Aoede", "Bella", "Heart", "Jessica", "Kore", "Nicole", "Nova", "River", "Sarah", "Sky", "Adam", "Echo", "Eric", "Fenrir", "Liam", "Michael", "Onyx", "Puck", "Santa", "Alice (UK)", "Emma (UK)", "Isabella (UK)", "Lily (UK)", "Daniel (UK)", "Fable (UK)", "George (UK)", "Lewis (UK)"), moreLangs = 7, noteEn = "Speed depends on the graphics chip. If the GPU cannot be used, the app switches to the CPU by itself.", noteAr = "تعتمد السرعة على معالج الرسوميات. إذا تعذر استخدامه ينتقل التطبيق تلقائيًا إلى المعالج المركزي.")
    private val kokoro_cpu = Model("kokoro-cpu", "Kokoro 82M (CPU)", Kind.TTS, Engine.KOKORO, Tier.BEST, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj/kokoro-int8-multi-lang-v1_0/resolve/main/model.int8.onnx", 114202993, "model.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/kokoro-int8-multi-lang-v1_0/resolve/main/tokens.txt", 687, "tokens.txt"),
        Dl("https://huggingface.co/csukuangfj/kokoro-int8-multi-lang-v1_0/resolve/main/voices.bin", 28200960, "voices.bin")),
        114202993, "82 M", "StyleTTS 2", "Apache 2.0", "https://huggingface.co/hexgrad/Kokoro-82M", 5, 1, null, 0,
        "The most natural English here, 28 voices. The slowest speaking model in our test, so expect to wait on long texts.",
        "أكثر إنجليزية طبيعية هنا، مع 28 صوتًا. وهو أبطأ نموذج نطق في اختبارنا، فتوقع الانتظار مع النصوص الطويلة.", phonemes = "en-us", voices = listOf("Alloy", "Aoede", "Bella", "Heart", "Jessica", "Kore", "Nicole", "Nova", "River", "Sarah", "Sky", "Adam", "Echo", "Eric", "Fenrir", "Liam", "Michael", "Onyx", "Puck", "Santa", "Alice (UK)", "Emma (UK)", "Isabella (UK)", "Lily (UK)", "Daniel (UK)", "Fable (UK)", "George (UK)", "Lewis (UK)"))
    private val zipvoice = Model("zipvoice", "ZipVoice Distill", Kind.TTS, Engine.ZIPVOICE, Tier.BEST, listOf("en"), listOf(
        Dl("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/sherpa-onnx-zipvoice-distill-int8-zh-en-emilia.tar.bz2", 109162785),
        Dl("https://github.com/k2-fsa/sherpa-onnx/releases/download/vocoder-models/vocos_24khz.onnx", 54157409, "vocos_24khz.onnx"),
        Dl("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/lexicon-en-us.txt", 6305773, "lexicon-en-us.txt")),
        184384720, "123 M", "Flow matching", "Apache 2.0", "https://huggingface.co/k2-fsa/ZipVoice", 5, 2, null, 2,
        "The closest voice copy here (similarity 0.84 of 1 in our test). English only. Needs a cloned voice with the words of its sample written down.",
        "أقرب نسخة للصوت هنا (تشابه 0.84 من 1 في اختبارنا). إنجليزي فقط. يحتاج إلى صوت مستنسخ مع كتابة كلمات عيّنته.", cloneNative = true)
    private val pocket = Model("pocket", "Pocket TTS", Kind.TTS, Engine.POCKET, Tier.BALANCED, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-pocket-tts-int8-2026-01-26/resolve/main/decoder.int8.onnx", 22693618, "decoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-pocket-tts-int8-2026-01-26/resolve/main/encoder.onnx", 72713165, "encoder.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-pocket-tts-int8-2026-01-26/resolve/main/lm_flow.int8.onnx", 9962530, "lm_flow.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-pocket-tts-int8-2026-01-26/resolve/main/lm_main.int8.onnx", 76341079, "lm_main.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-pocket-tts-int8-2026-01-26/resolve/main/text_conditioner.onnx", 16388343, "text_conditioner.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-pocket-tts-int8-2026-01-26/resolve/main/token_scores.json", 123616, "token_scores.json"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-pocket-tts-int8-2026-01-26/resolve/main/vocab.json", 69478, "vocab.json")),
        198098735, "", "Language model on audio", "CC BY 4.0", "https://huggingface.co/kyutai/pocket-tts", 3, 3, null, 4,
        "Clones a voice from the sample alone, no written words needed. Results vary: a clean, clear sample matters a lot, and it sometimes drops a word.",
        "يستنسخ الصوت من العيّنة وحدها دون كتابة كلماتها. النتائج متفاوتة: نقاء العيّنة مهم جدًا، وقد يسقط كلمة أحيانًا.", cloneNative = true)
    private val moonshine_ar = Model("moonshine-ar", "Moonshine Base Arabic", Kind.STT, Engine.MOONSHINE, Tier.FAST, listOf("ar"), listOf(
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-base-ar-quantized-2026-02-27/resolve/main/decoder_model_merged.ort", 109424552, "decoder_model_merged.ort"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-base-ar-quantized-2026-02-27/resolve/main/encoder_model.ort", 31326824, "encoder_model.ort"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-base-ar-quantized-2026-02-27/resolve/main/tokens.txt", 549350, "tokens.txt")),
        140751376, "", "Encoder-decoder", "Moonshine Community", "https://huggingface.co/moonshine-ai/moonshine-base-ar", 4, 4, 14, null,
        "The best small choice for Arabic: fewer than half the mistakes of Whisper small, at a fraction of the size.",
        "أفضل خيار صغير للعربية: أقل من نصف أخطاء Whisper small وبحجم أصغر بكثير.", noteEn = "The Moonshine Community license limits commercial use. Read it on the model page.", noteAr = "ترخيص Moonshine Community يقيّد الاستخدام التجاري. اقرأه في صفحة النموذج.")
    private val moonshine_en_tiny = Model("moonshine-en-tiny", "Moonshine Tiny English", Kind.STT, Engine.MOONSHINE, Tier.FAST, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27/resolve/main/decoder_model_merged.ort", 30412256, "decoder_model_merged.ort"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27/resolve/main/encoder_model.ort", 13281600, "encoder_model.ort"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27/resolve/main/tokens.txt", 549350, "tokens.txt")),
        43693856, "", "Encoder-decoder", "MIT", "https://huggingface.co/moonshine-ai/moonshine-tiny", 3, 5, null, 17,
        "Tiny and instant. Fine for short English notes.",
        "صغير وفوري. مناسب للملاحظات الإنجليزية القصيرة.")
    private val moonshine_en = Model("moonshine-en", "Moonshine Base English", Kind.STT, Engine.MOONSHINE, Tier.FAST, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-base-en-quantized-2026-02-27/resolve/main/decoder_model_merged.ort", 109424400, "decoder_model_merged.ort"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-base-en-quantized-2026-02-27/resolve/main/encoder_model.ort", 31326816, "encoder_model.ort"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-moonshine-base-en-quantized-2026-02-27/resolve/main/tokens.txt", 549350, "tokens.txt")),
        140751216, "", "Encoder-decoder", "MIT", "https://huggingface.co/moonshine-ai/moonshine-base", 4, 5, null, 8,
        "Nearly as accurate as the big English models and several times faster.",
        "قريب من دقة النماذج الإنجليزية الكبيرة وأسرع منها بعدة مرات.")
    private val kroko_en = Model("kroko-en", "Kroko Live English", Kind.STT, Engine.STREAM, Tier.FAST, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06/resolve/main/decoder.onnx", 617488, "decoder.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06/resolve/main/encoder.onnx", 70092599, "encoder.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06/resolve/main/joiner.onnx", 336817, "joiner.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-kroko-2025-08-06/resolve/main/tokens.txt", 6310, "tokens.txt")),
        71046904, "", "Streaming Zipformer", "-", "https://huggingface.co/Banafo/Kroko-ASR", 3, 5, null, 17,
        "Writes words while you are still speaking. Light enough to run for a long time.",
        "يكتب الكلمات وأنت ما زلت تتكلم. خفيف ويمكن تشغيله مدة طويلة.")
    private val whisper_base = Model("whisper-base", "Whisper Base", Kind.STT, Engine.WHISPER, Tier.FAST, listOf("ar", "en"), listOf(
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main/base-decoder.int8.onnx", 130672026, "base-decoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main/base-encoder.int8.onnx", 29120534, "base-encoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-base/resolve/main/base-tokens.txt", 816730, "base-tokens.txt")),
        159792560, "74 M", "Encoder-decoder", "Apache 2.0", "https://huggingface.co/openai/whisper-base", 2, 4, 55, 12,
        "The classic small model. Good English, weak Arabic. Can translate Arabic speech to English text.",
        "النموذج الصغير الشهير. إنجليزيته جيدة وعربيته ضعيفة. يستطيع ترجمة الكلام العربي إلى نص إنجليزي.", moreLangs = 97)
    private val whisper_small = Model("whisper-small", "Whisper Small", Kind.STT, Engine.WHISPER, Tier.BALANCED, listOf("ar", "en"), listOf(
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-decoder.int8.onnx", 262226114, "small-decoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-encoder.int8.onnx", 112442483, "small-encoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-small/resolve/main/small-tokens.txt", 816730, "small-tokens.txt")),
        374668597, "244 M", "Encoder-decoder", "Apache 2.0", "https://huggingface.co/openai/whisper-small", 3, 3, 31, 6,
        "Very good English and usable Arabic in one model, plus translation to English.",
        "إنجليزية ممتازة وعربية مقبولة في نموذج واحد، مع الترجمة إلى الإنجليزية.", moreLangs = 97)
    private val whisper_turbo = Model("whisper-turbo", "Whisper Large v3 Turbo", Kind.STT, Engine.WHISPER, Tier.BEST, listOf("ar", "en"), listOf(
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-turbo/resolve/main/turbo-decoder.int8.onnx", 361080764, "turbo-decoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-turbo/resolve/main/turbo-encoder.int8.onnx", 674716297, "turbo-encoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-whisper-turbo/resolve/main/turbo-tokens.txt", 816730, "turbo-tokens.txt")),
        1035797061, "809 M", "Encoder-decoder", "MIT", "https://huggingface.co/openai/whisper-large-v3-turbo", 5, 2, 12, 6,
        "High accuracy in Arabic and English, and many more languages. Takes over 1 GB of memory.",
        "دقة عالية بالعربية والإنجليزية ولغات كثيرة أخرى. يحتاج إلى أكثر من 1 غيغابايت من الذاكرة.", moreLangs = 97)
    private val nemotron = Model("nemotron", "Nemotron 3.5 Live", Kind.STT, Engine.STREAM, Tier.BEST, listOf("ar", "en"), listOf(
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11/resolve/main/decoder.int8.onnx", 14978075, "decoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11/resolve/main/encoder.int8.onnx", 657601403, "encoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11/resolve/main/joiner.int8.onnx", 9504438, "joiner.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj2/sherpa-onnx-nemotron-3.5-asr-streaming-0.6b-560ms-int8-2026-06-11/resolve/main/tokens.txt", 131440, "tokens.txt")),
        682083916, "600 M", "Streaming transducer", "OpenMDW 1.1", "https://huggingface.co/nvidia/nemotron-3.5-asr-streaming-0.6b", 5, 1, 9, 12,
        "Writes Arabic and English live, and made the fewest Arabic mistakes in our test. Heavy: it may lag behind fast speech.",
        "يكتب العربية والإنجليزية مباشرة، وسجّل أقل أخطاء عربية في اختبارنا. ثقيل، وقد يتأخر عن الكلام السريع.", moreLangs = 33)
    private val parakeet = Model("parakeet", "Parakeet Ultra", Kind.STT, Engine.NEMO, Tier.BEST, listOf("en"), listOf(
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-ultra-int8/resolve/main/decoder.int8.onnx", 11845274, "decoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-ultra-int8/resolve/main/encoder.int8.onnx", 652282345, "encoder.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-ultra-int8/resolve/main/joiner.int8.onnx", 6355277, "joiner.int8.onnx"),
        Dl("https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-ultra-int8/resolve/main/tokens.txt", 93939, "tokens.txt")),
        670482896, "600 M", "Transducer (TDT)", "CC BY 4.0", "https://huggingface.co/moondream/parakeet-ultra", 5, 4, null, 8,
        "Fast for its size and accurate in English and 24 European languages. No Arabic. Uses a lot of memory.",
        "سريع قياسًا إلى حجمه ودقيق بالإنجليزية و24 لغة أوروبية. لا يدعم العربية، ويستهلك ذاكرة كبيرة.", moreLangs = 24)
    val openvoice = Model("openvoice", "OpenVoice V2", Kind.HELPER, Engine.OPENVOICE, Tier.BALANCED, listOf("ar", "en"), listOf(
        Dl("https://huggingface.co/moonbox-dev/OpenVoiceV2-ONNX/resolve/main/int8/ref_encoder.onnx", 836521, "ref_encoder.onnx"),
        Dl("https://huggingface.co/moonbox-dev/OpenVoiceV2-ONNX/resolve/main/int8/converter.onnx", 32664984, "converter.onnx")),
        33501505, "33 M", "Voice conversion", "MIT", "https://huggingface.co/moonbox-dev/OpenVoiceV2-ONNX", 4, 4, null, null,
        "The voice changer. Gives any speaking model your cloned voice, in Arabic and English, and can re-voice recordings.",
        "مغيّر الصوت. يمنح أي نموذج نطق صوتك المستنسخ بالعربية والإنجليزية، ويغيّر صوت التسجيلات.",
        noteEn = "In our test the similarity to the target voice rose from about 0.2 to 0.5 (1 is identical), and the words stayed clear.", noteAr = "في اختبارنا ارتفع التشابه مع الصوت المطلوب من نحو 0.2 إلى 0.5 (1 يعني التطابق) وبقيت الكلمات واضحة.")
    val catt = Model("catt", "CATT Tashkeel", Kind.HELPER, Engine.CATT, Tier.FAST, listOf("ar"), listOf(
        Dl("https://github.com/abjadai/catt/releases/download/v2/eo_model_onnx.zip", 72109998)),
        77952441, "19 M", "Character transformer", "Apache 2.0", "https://github.com/abjadai/catt", 4, 5, null, null,
        "Adds tashkeel to Arabic text, so Piper and Nabra read words correctly. Also available in the text editor.",
        "يضيف التشكيل إلى النص العربي ليقرأ Piper وNabra الكلمات بشكل صحيح. متاح أيضًا في محرر النصوص.")
    val all = listOf(supertonic3, piper_ar_kareem, piper_ar_miro, nabra_ar, piper_en_lessac, piper_en_ryan, kitten_nano, kitten_mini, kokoro_gpu, kokoro_cpu, zipvoice, pocket, moonshine_ar, moonshine_en_tiny, moonshine_en, kroko_en, whisper_base, whisper_small, whisper_turbo, nemotron, parakeet, openvoice, catt)
    val starterTts = listOf("supertonic3", "piper-ar-kareem", "piper-en-lessac")
    val starterStt = listOf("moonshine-ar", "moonshine-en", "whisper-small")
    fun find(id: String) = all.firstOrNull { it.id == id }
}
