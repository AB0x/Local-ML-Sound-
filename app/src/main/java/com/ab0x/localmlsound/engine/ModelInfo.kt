package com.ab0x.localmlsound.engine

import com.ab0x.localmlsound.data.tr

/** One statement in English and Arabic. */
class T2(private val en: String, private val ar: String) { val text get() = tr(en, ar) }
private infix fun String.ar(a: String) = T2(this, a)

/**
 * What a model is good for, and what it can and cannot do.
 * Measured with tools/bench.py and tools/caps.py wherever a claim is about results; noise = word mistakes with loud background noise (10 dB).
 */
class ModelInfo(val best: T2, val can: List<T2>, val cannot: List<T2>, private val noiseAr: Int? = null, private val noiseEn: Int? = null) {
    val noise get() = listOfNotNull(noiseAr?.let { tr("Arabic", "عربي") + " $it%" }, noiseEn?.let { tr("English", "إنجليزي") + " $it%" }).joinToString(" · ")

    companion object {
        private val offline = "Works without internet after the download" ar "يعمل دون إنترنت بعد التحميل"
        private val enNumbers = "Reads numbers, dates, prices and abbreviations in English" ar "يقرأ الأرقام والتواريخ والأسعار والاختصارات بالإنجليزية"
        private val speed = "Speaks faster or slower without changing the pitch" ar "يتكلم أسرع أو أبطأ دون تغيير طبقة الصوت"
        private val withClone = "Speaks with your cloned voice, through OpenVoice" ar "ينطق بصوتك المستنسخ عبر OpenVoice"
        private val noFeeling = "No control over emotion or emphasis" ar "لا يمكن التحكم في المشاعر أو التشديد"
        private val oneVoice = "Has only one voice of its own" ar "له صوت واحد فقط"
        private val noArabicTts = "Does not speak Arabic: it reads out the names of the letters instead" ar "لا ينطق العربية، بل يقرأ أسماء الحروف بدلًا من الكلمة"
        private val noMix = "English names inside an Arabic sentence usually come out wrong. Write them in Arabic letters" ar "الأسماء الإنجليزية داخل جملة عربية تخرج خاطئة غالبًا. اكتبها بحروف عربية"
        private val arNumbers = "Reads Arabic numbers and dates written as digits" ar "يقرأ الأرقام والتواريخ العربية المكتوبة رقمًا"
        private val needsMarks = "Reads poorly without tashkeel. Turn on the CATT helper" ar "قراءته ضعيفة دون تشكيل. فعّل أداة CATT"
        private val formal = "Tested with formal Arabic only. Dialects may give more mistakes" ar "اختُبر بالفصحى فقط. قد تزيد الأخطاء مع اللهجات"
        private val live = "Shows words live while you speak, and writes audio and video files" ar "يعرض الكلمات أثناء كلامك، ويكتب ملفات الصوت والفيديو"
        private val punct = "Adds punctuation and capital letters" ar "يضيف علامات الترقيم والحروف الكبيرة"
        private val noWho = "Does not tell who is speaking" ar "لا يحدد من المتكلم"
        private val noArabicStt = "Does not understand Arabic" ar "لا يفهم العربية"
        private val invents = "Can invent words from background noise when nobody speaks. The app skips silence to reduce this" ar "قد يخترع كلمات من ضوضاء الخلفية عندما لا يتكلم أحد. يتخطى التطبيق الصمت للتقليل من ذلك"
        private val quiet = "Stays silent when nobody speaks" ar "لا يكتب شيئًا عندما لا يتكلم أحد"
        private val translate = "Writes English text from Arabic speech (translation)" ar "يكتب نصًا إنجليزيًا من كلام عربي (ترجمة)"

        private val all: Map<String, ModelInfo> = mapOf(
            "supertonic3" to ModelInfo("Everyday reading in Arabic and English, and as the base for your cloned voice" ar "القراءة اليومية بالعربية والإنجليزية، وكأساس لصوتك المستنسخ",
                listOf("Speaks Arabic and English, and switches between them sentence by sentence" ar "ينطق العربية والإنجليزية ويبدّل بينهما من جملة إلى أخرى", "Reads Arabic correctly without tashkeel" ar "يقرأ العربية بشكل صحيح دون تشكيل", enNumbers, "Lets you trade speed for quality with the steps setting" ar "يتيح الموازنة بين السرعة والجودة من إعداد الخطوات", withClone),
                listOf("Often misreads digits in Arabic text. Write 25 as خمسة وعشرون" ar "كثيرًا ما يخطئ في قراءة الأرقام داخل النص العربي. اكتب 25 هكذا: خمسة وعشرون", noMix, noFeeling)),
            "piper-ar-kareem" to ModelInfo("Long Arabic texts, and texts with numbers and dates" ar "النصوص العربية الطويلة، والنصوص التي فيها أرقام وتواريخ",
                listOf("Starts speaking almost at once, even on long texts" ar "يبدأ الكلام فورًا تقريبًا حتى مع النصوص الطويلة", arNumbers, speed, withClone),
                listOf(needsMarks, "Sounds a little robotic" ar "يبدو آليًا بعض الشيء", noMix, "Does not speak English" ar "لا ينطق الإنجليزية", oneVoice)),
            "piper-ar-miro" to ModelInfo("A second fast Arabic voice for plain text" ar "صوت عربي سريع ثانٍ للنصوص البسيطة",
                listOf("As fast and small as Kareem" ar "بسرعة كريم وحجمه", speed, withClone),
                listOf(needsMarks, "Read digits wrongly in our test. Use Kareem for numbers" ar "أخطأ في قراءة الأرقام في اختبارنا. استخدم كريم للأرقام", noMix, "Does not speak English" ar "لا ينطق الإنجليزية", oneVoice)),
            "nabra-ar" to ModelInfo("Short formal Arabic where a smoother voice matters more than speed" ar "النصوص الفصحى القصيرة عندما تكون سلاسة الصوت أهم من السرعة",
                listOf("Speaks formal Arabic with a more natural flow than Piper" ar "ينطق الفصحى بانسياب أقرب إلى الطبيعي من Piper", arNumbers, withClone),
                listOf(needsMarks, "Made more reading mistakes than Piper with tashkeel (9% against 3%)" ar "أخطاؤه في القراءة أكثر من Piper مع التشكيل (9% مقابل 3%)", noMix, "Does not speak English" ar "لا ينطق الإنجليزية", oneVoice)),
            "piper-en-lessac" to ModelInfo("Very long English texts and older phones" ar "النصوص الإنجليزية الطويلة جدًا والهواتف القديمة",
                listOf("The quickest English voice here" ar "أسرع صوت إنجليزي هنا", enNumbers, speed, withClone), listOf(noArabicTts, noFeeling, oneVoice)),
            "piper-en-ryan" to ModelInfo("English narration when Lessac sounds too thin" ar "السرد الإنجليزي عندما يبدو Lessac رفيعًا",
                listOf("Fuller sound than Lessac and still fast" ar "صوت أغنى من Lessac ويبقى سريعًا", enNumbers, speed, withClone), listOf(noArabicTts, noFeeling, oneVoice)),
            "kitten-nano" to ModelInfo("Trying several English voices with the smallest download" ar "تجربة عدة أصوات إنجليزية بأصغر تحميل",
                listOf("Offers 8 voices in under 30 MB" ar "يقدم 8 أصوات في أقل من 30 ميغابايت", "Reads numbers and dates in English" ar "يقرأ الأرقام والتواريخ بالإنجليزية", withClone),
                listOf(noArabicTts, "Can stumble on names and leave out the currency in prices" ar "قد يتعثر في الأسماء ويسقط العملة من الأسعار", noFeeling)),
            "kitten-mini" to ModelInfo("Expressive English when quality matters more than speed" ar "إنجليزية معبّرة عندما تكون الجودة أهم من السرعة",
                listOf("The same 8 voices as Nano, clearer on names" ar "أصوات Nano الثمانية نفسها، وأوضح في الأسماء", "Reads numbers and dates in English" ar "يقرأ الأرقام والتواريخ بالإنجليزية", withClone),
                listOf(noArabicTts, "Left out the currency in a price in our test" ar "أسقط العملة من السعر في اختبارنا", noFeeling)),
            "kokoro-gpu" to ModelInfo("Natural English on a phone with a strong graphics chip" ar "إنجليزية طبيعية على هاتف بمعالج رسوميات قوي",
                listOf("Offers 28 American and British voices" ar "يقدم 28 صوتًا أمريكيًا وبريطانيًا", "Uses the GPU for its heaviest part and leaves the CPU freer" ar "يستخدم GPU لأثقل جزء فيخفف العبء عن CPU", withClone),
                listOf("Does not speak Arabic" ar "لا ينطق العربية", "Has not been tested on a real GPU by us yet. Compare it with the CPU version on your phone" ar "لم نختبره بعد على GPU حقيقي. قارنه بنسخة CPU على هاتفك", "A sentence cannot be stopped halfway" ar "لا يمكن إيقاف الجملة في منتصفها", noFeeling)),
            "kokoro-cpu" to ModelInfo("Short, polished English: titles, announcements, a video voice-over" ar "إنجليزية قصيرة ومتقنة: عناوين وإعلانات وتعليق على فيديو",
                listOf("Offers 28 American and British voices" ar "يقدم 28 صوتًا أمريكيًا وبريطانيًا", enNumbers, withClone), listOf(noArabicTts, "Too slow to play live on long texts" ar "أبطأ من أن يُشغّل مباشرة مع النصوص الطويلة", noFeeling)),
            "zipvoice" to ModelInfo("The closest copy of a voice, for short English sentences" ar "أقرب نسخة من الصوت للجمل الإنجليزية القصيرة",
                listOf("Copies a voice and its speaking style from one sample" ar "ينسخ الصوت وأسلوب الكلام من عيّنة واحدة", "Lets you trade speed for quality with the steps setting" ar "يتيح الموازنة بين السرعة والجودة من إعداد الخطوات"),
                listOf("Skips digits completely. Write 25 as twenty-five" ar "يتخطى الأرقام تمامًا. اكتب 25 هكذا: twenty-five", "Reads abbreviations such as NASA badly" ar "قراءته للاختصارات مثل NASA ضعيفة", "Does not speak Arabic. Use OpenVoice for that" ar "لا ينطق العربية. استخدم OpenVoice لذلك", "Does not work without a cloned voice whose sample is in English, with its exact words" ar "لا يعمل دون صوت مستنسخ عيّنته بالإنجليزية مع كلماتها الدقيقة")),
            "pocket" to ModelInfo("Trying a quick English voice copy with no typing" ar "تجربة نسخ سريع لصوت إنجليزي دون كتابة",
                listOf("Copies a voice from the sample alone" ar "ينسخ الصوت من العيّنة وحدها", "Starts speaking sooner than ZipVoice" ar "يبدأ الكلام أسرع من ZipVoice"),
                listOf("Not reliable: it lost words, and one sentence with a date failed completely in our test" ar "غير موثوق: أسقط كلمات، وفشل تمامًا في جملة فيها تاريخ في اختبارنا", "Does not speak Arabic. Use OpenVoice for that" ar "لا ينطق العربية. استخدم OpenVoice لذلك", "Does not work without a cloned voice" ar "لا يعمل دون صوت مستنسخ")),

            "moonshine-ar" to ModelInfo("Live Arabic notes and voice messages in a quiet place" ar "الملاحظات العربية المباشرة والرسائل الصوتية في مكان هادئ",
                listOf(live, "Understands formal Arabic well for its small size" ar "يفهم الفصحى جيدًا قياسًا إلى حجمه الصغير"), listOf("Does not understand English" ar "لا يفهم الإنجليزية", "Mistakes double when it is noisy" ar "تتضاعف الأخطاء في الضوضاء", formal, invents, noWho), noiseAr = 32),
            "moonshine-en-tiny" to ModelInfo("Quick English commands and short notes" ar "الأوامر الإنجليزية السريعة والملاحظات القصيرة",
                listOf(live, punct, "Uses the least memory of the listening models" ar "الأقل استهلاكًا للذاكرة بين نماذج الاستماع"), listOf(noArabicStt, "Weak in noise" ar "ضعيف في الضوضاء", invents, noWho), noiseEn = 39),
            "moonshine-en" to ModelInfo("Everyday English dictation in a quiet place" ar "الإملاء الإنجليزي اليومي في مكان هادئ",
                listOf(live, punct, quiet), listOf(noArabicStt, "Weak in noise. Whisper Small or Parakeet cope better" ar "ضعيف في الضوضاء. Whisper Small أو Parakeet أفضل", noWho), noiseEn = 38),
            "kroko-en" to ModelInfo("Long live English captions: talks, calls on speaker, lectures" ar "النص المباشر الطويل بالإنجليزية: المحاضرات والمكالمات على السماعة",
                listOf("The lightest live model, made for listening without a break" ar "أخف نموذج مباشر، مصمم للاستماع المتواصل", punct, "Loses little accuracy in noise" ar "لا يفقد الكثير من دقته في الضوضاء", quiet), listOf(noArabicStt, "Less accurate than the others in a quiet room" ar "أقل دقة من غيره في مكان هادئ", noWho), noiseEn = 26),
            "whisper-base" to ModelInfo("English files, and a rough translation of Arabic speech" ar "الملفات الإنجليزية، وترجمة تقريبية للكلام العربي",
                listOf(live, punct, translate, "Detects by itself whether you speak Arabic or English" ar "يكتشف تلقائيًا إن كنت تتكلم العربية أو الإنجليزية"), listOf("Gets about half of the Arabic words wrong. Use Moonshine Arabic instead" ar "يخطئ في نحو نصف الكلمات العربية. استخدم Moonshine العربي بدلًا منه", invents, noWho), 71, 30),
            "whisper-small" to ModelInfo("Accurate English, and translating Arabic speech to English" ar "الإنجليزية الدقيقة، وترجمة الكلام العربي إلى الإنجليزية",
                listOf(live, punct, translate, "Copes well with noise in English" ar "يتعامل جيدًا مع الضوضاء بالإنجليزية", "Detects by itself whether you speak Arabic or English" ar "يكتشف تلقائيًا إن كنت تتكلم العربية أو الإنجليزية"), listOf("Gets about a third of the Arabic words wrong" ar "يخطئ في نحو ثلث الكلمات العربية", invents, noWho), 42, 14),
            "whisper-turbo" to ModelInfo("Important recordings in either language, and noisy ones" ar "التسجيلات المهمة بأي من اللغتين، والتسجيلات المليئة بالضوضاء",
                listOf("The best with noise, in Arabic and English" ar "الأفضل مع الضوضاء بالعربية والإنجليزية", punct, "Detects by itself whether you speak Arabic or English" ar "يكتشف تلقائيًا إن كنت تتكلم العربية أو الإنجليزية"), listOf("Cannot translate. Use Whisper Small for that" ar "لا يترجم. استخدم Whisper Small لذلك", "Live words come with a delay. It suits files better" ar "تتأخر الكلمات في الوضع المباشر. يناسب الملفات أكثر", "Needs over 1 GB of memory, so other apps may be closed" ar "يحتاج أكثر من 1 غيغابايت من الذاكرة، فقد تُغلق تطبيقات أخرى", formal, invents), 19, 10),
            "nemotron" to ModelInfo("The most accurate Arabic, from files or live" ar "أدق عربية، من الملفات أو مباشرة",
                listOf("Made for live use, in Arabic and English" ar "مصمم للاستخدام المباشر بالعربية والإنجليزية", "Made the fewest Arabic mistakes, also in noise" ar "أقل أخطاء بالعربية، حتى في الضوضاء", punct, quiet), listOf("The slowest here. If it falls behind your speech, use Moonshine Arabic for live work" ar "الأبطأ هنا. إذا تأخر عن كلامك فاستخدم Moonshine العربي للوضع المباشر", formal, noWho), 19, 26),
            "parakeet" to ModelInfo("Long English recordings, also with background noise" ar "التسجيلات الإنجليزية الطويلة، حتى مع الضوضاء",
                listOf(live, punct, "Copes very well with noise" ar "ممتاز مع الضوضاء", quiet), listOf(noArabicStt, "Takes a lot of memory for a single language" ar "يستهلك ذاكرة كبيرة مقابل لغة واحدة", noWho), noiseEn = 12),

            "openvoice" to ModelInfo("Hearing any text in your own voice, above all in Arabic" ar "سماع أي نص بصوتك، وخاصة بالعربية",
                listOf("Works with every voice in Speak, in both languages" ar "يعمل مع كل الأصوات في النطق وباللغتين", "Changes the voice of an existing recording" ar "يغيّر صوت تسجيل موجود", "Needs only 5 to 15 seconds of your voice, in any language" ar "يكفيه من 5 إلى 15 ثانية من صوتك بأي لغة"),
                listOf("Copies how a voice sounds, not the accent, rhythm or mood" ar "ينسخ طابع الصوت، لا اللهجة ولا الإيقاع ولا المزاج", "The result is similar, not identical. Choose a base voice close to yours: a man's for a man, a woman's for a woman" ar "النتيجة مشابهة وليست مطابقة. اختر صوتًا أساسيًا قريبًا من صوتك: رجل لرجل وامرأة لامرأة", "Noise in the sample ends up in the voice" ar "الضوضاء في العيّنة تنتقل إلى الصوت")),
            "catt" to ModelInfo("Making Piper and Nabra read Arabic correctly" ar "جعل Piper وNabra يقرآن العربية بشكل صحيح",
                listOf("Adds tashkeel automatically before speaking, and in the text editor" ar "يضيف التشكيل تلقائيًا قبل النطق وفي محرر النصوص", "Leaves text that already has tashkeel alone when speaking" ar "يترك النص المشكّل مسبقًا كما هو عند النطق"),
                listOf("Can guess names and rare words wrongly. Correct them by hand in the editor" ar "قد يخطئ في الأسماء والكلمات النادرة. صحّحها بيدك في المحرر", "Does not correct spelling" ar "لا يصحح الإملاء")))
        fun of(m: Model) = all.getValue(m.id)
        val ids get() = all.keys
        val forAll = offline
    }
}
