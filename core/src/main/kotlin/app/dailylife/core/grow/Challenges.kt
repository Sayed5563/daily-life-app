package app.dailylife.core.grow

import java.time.LocalDate
import kotlin.random.Random

enum class ChallengeType { NEW, UNCOMFORTABLE, UNEXPECTED }

data class ChallengeIdea(val id: String, val type: ChallengeType, val en: String, val ar: String)

object ChallengePicker {
    /**
     * The same date and skip always give the same idea. Ideas done recently are left out
     * unless that would leave nothing, in which case every idea is eligible.
     */
    fun forDate(date: LocalDate, recentlyDone: Set<String>, skip: Int): ChallengeIdea {
        val all = ChallengeIdeas.all
        val eligible = all.filter { it.id !in recentlyDone }.ifEmpty { all }
        val shuffled = eligible.shuffled(Random(date.toEpochDay()))
        return shuffled[skip.mod(shuffled.size)]
    }
}

object ChallengeIdeas {
    private fun new(id: String, en: String, ar: String) =
        ChallengeIdea("new-$id", ChallengeType.NEW, en, ar)

    private fun unc(id: String, en: String, ar: String) =
        ChallengeIdea("unc-$id", ChallengeType.UNCOMFORTABLE, en, ar)

    private fun unx(id: String, en: String, ar: String) =
        ChallengeIdea("unx-$id", ChallengeType.UNEXPECTED, en, ar)

    val all: List<ChallengeIdea> = listOf(
        // NEW: something you have not done before
        new("cook-dish", "Cook something you have never cooked before.", "اطبخ طبخة لم تجرّبها من قبل."),
        new("origami", "Learn to fold a paper boat or crane from a free tutorial.", "تعلّم طيّ قارب أو طائر من الورق من شرح مجاني."),
        new("ten-words", "Learn ten words in a language you do not speak.", "تعلّم عشر كلمات من لغة لا تتكلّمها."),
        new("sketch-object", "Draw the nearest object in five minutes, however it turns out.", "ارسم أقرب شيء إليك خلال خمس دقائق، مهما كانت النتيجة."),
        new("route", "Take a different route to your next destination.", "اسلك طريقًا مختلفًا إلى وجهتك القادمة."),
        new("knot", "Learn a new knot, such as a bowline, and tie it ten times.", "تعلّم عقدة جديدة وأعد ربطها عشر مرات."),
        new("fruit", "Try a fruit or vegetable you have never eaten.", "جرّب فاكهة أو خضارًا لم تأكله من قبل."),
        new("handwriting", "Write a page by hand in a handwriting style that is not yours.", "اكتب صفحة بخط اليد بأسلوب مختلف عن خطّك."),
        new("dua", "Learn the meaning of a short dua you already say, line by line.", "تعلّم معنى دعاء قصير تقوله دائمًا، سطرًا سطرًا."),
        new("stretch", "Learn a new stretch from a free guide and hold it for a minute.", "تعلّم تمرين إطالة جديدًا من دليل مجاني وثبّته دقيقة."),
        new("calligraphy", "Write your name in Arabic calligraphy, then try a second style.", "اكتب اسمك بالخط العربي، ثم جرّب نمطًا ثانيًا."),
        new("fact-explain", "Learn one surprising fact and explain it to someone in two minutes.", "تعلّم معلومة مدهشة واشرحها لأحدهم في دقيقتين."),
        new("drink", "Make a hot drink in a way you have never tried, such as a new spice in your tea.", "حضّر مشروبًا ساخنًا بطريقة جديدة، كتجربة بهار مختلف في الشاي."),
        new("tidy-corner", "Pick a corner you never tidy and sort it out.", "اختر ركنًا لا ترتّبه عادةً ورتّبه."),
        new("memorise-verse", "Memorise one short ayah of the Qur'an and recite it from memory.", "احفظ آية قصيرة وردّدها عن ظهر قلب."),
        new("map-skill", "Find your way somewhere nearby using only the street names, with no map app.", "اهتدِ إلى مكان قريب بأسماء الشوارع فقط، دون تطبيق خرائط."),
        new("recipe-swap", "Cook a favourite dish with one ingredient swapped for something new.", "اطبخ أكلتك المفضّلة مع استبدال مكوّن واحد بآخر جديد."),
        new("local-history", "Read about the history of your street or neighbourhood.", "اقرأ عن تاريخ شارعك أو حيّك."),

        // UNCOMFORTABLE: a small stretch outside the comfort zone
        unc("cold-shower", "Cold shower for the last two minutes.", "خذ دشًّا باردًا في آخر دقيقتين."),
        unc("talk-newcomer", "Start a conversation with someone new at the centre or on campus.", "ابدأ حديثًا مع شخص جديد في المركز أو الجامعة."),
        unc("ask-help", "Ask someone for a small piece of help you could manage alone.", "اطلب من أحدهم مساعدة صغيرة كنت تستطيع إنجازها وحدك."),
        unc("phone-call", "Ring someone instead of texting them.", "اتصل بأحدهم بدل أن تراسله."),
        unc("compliment", "Give a sincere compliment to someone you do not know well.", "امدح شخصًا لا تعرفه جيدًا مدحًا صادقًا."),
        unc("say-no", "Politely say no to something you would normally agree to out of habit.", "قل «لا» بلطف لأمر توافق عليه عادةً دون تفكير."),
        unc("apologise", "Apologise to someone you owe an apology, even if it is small.", "اعتذر لمن أخطأت في حقّه، ولو كان الخطأ صغيرًا."),
        unc("stand-up-speak", "Stand up and explain an idea out loud for two minutes, to a person or the wall.", "قف واشرح فكرة بصوت عالٍ لمدة دقيقتين، لشخص أو للجدار."),
        unc("walk-fast", "Walk at a brisk pace for ten minutes, a little faster than comfortable.", "امشِ بخطى سريعة عشر دقائق، أسرع قليلًا مما يريحك."),
        unc("plank", "Hold a plank until it is properly hard, rest, then go again.", "اثبت على وضعية البلانك حتى تصعب فعلًا، ثم ارتح وأعد."),
        unc("no-phone-wait", "Wait for something with your phone put away, and just look around.", "انتظر شيئًا وهاتفك في جيبك، وتأمّل ما حولك."),
        unc("ask-question", "Ask a question in a class, meeting or group that you would normally keep to yourself.", "اطرح سؤالًا في محاضرة أو اجتماع كنت ستحتفظ به لنفسك."),
        unc("mistake-admit", "Tell someone about a mistake you made recently.", "أخبر أحدهم بخطأ ارتكبته مؤخرًا."),
        unc("eye-contact", "Greet three people today with a smile and proper eye contact.", "حيِّ ثلاثة أشخاص اليوم بابتسامة ونظرة مباشرة."),
        unc("hard-task", "Do the task you have been putting off, for just fifteen minutes.", "اعمل على المهمة التي تؤجّلها، خمس عشرة دقيقة فقط."),
        unc("give-feedback", "Kindly tell a friend one thing you appreciate about them.", "قل لصديق بلطف أمرًا واحدًا تقدّره فيه."),
        unc("offer-seat", "Offer your seat or your help to a stranger.", "اعرض مقعدك أو مساعدتك على شخص لا تعرفه."),
        unc("early-start", "Start something hard first thing, before checking anything else.", "ابدأ أصعب مهمة أول شيء، قبل أن تتفقّد أي شيء آخر."),

        // UNEXPECTED: a small surprise for yourself or someone else
        unx("leeds-street", "Walk a street in Leeds you have never been on.", "امشِ في شارع في ليدز لم تمرّ به من قبل."),
        unx("thank-note", "Write a short thank-you note to someone and give it to them.", "اكتب ملاحظة شكر قصيرة لأحدهم وسلّمها له."),
        unx("old-friend", "Message someone you have not spoken to in over a year.", "راسل شخصًا لم تكلّمه منذ أكثر من سنة."),
        unx("sit-somewhere", "Sit somewhere you never sit, and watch for ten minutes.", "اجلس في مكان لا تجلس فيه عادةً وراقب عشر دقائق."),
        unx("small-gift", "Give a small, cheap gift to a family member for no reason.", "أهدِ أحد أفراد عائلتك هدية بسيطة بلا مناسبة."),
        unx("photo-walk", "Take a short walk and photograph five things you normally ignore.", "امشِ قليلًا وصوّر خمسة أشياء تتجاهلها عادةً."),
        unx("cook-for-other", "Make a simple snack or drink for someone who is not expecting it.", "حضّر وجبة خفيفة أو مشروبًا لشخص لا يتوقّع ذلك."),
        unx("pick-litter", "Pick up litter along one street.", "التقط القمامة من شارع واحد."),
        unx("elder-story", "Ask an older relative or neighbour to tell you a story from their youth.", "اطلب من قريب أو جار أكبر سنًّا أن يحكي لك قصة من شبابه."),
        unx("letter-future", "Write a short letter to yourself to open in a year.", "اكتب رسالة قصيرة لنفسك لتفتحها بعد سنة."),
        unx("stranger-greeting", "Say salaam to someone you pass who you would normally walk by.", "ألقِ السلام على من تمرّ به ولا تسلّم عليه عادةً."),
        unx("random-page", "Open a book to a random page and read it with full attention.", "افتح كتابًا على صفحة عشوائية واقرأها بتركيز كامل."),
        unx("sky-watch", "Go outside and look at the sky for five quiet minutes.", "اخرج وتأمّل السماء خمس دقائق هادئة."),
        unx("swap-seat", "Swap places with someone at the table or in the room, just to see it differently.", "بدّل مكانك مع شخص على الطاولة أو في الغرفة لترى المكان بشكل مختلف."),
        unx("surprise-call", "Ring a relative just to say you were thinking of them.", "اتصل بقريب لتقول له إنك تذكرته."),
        unx("different-tea", "Ask a friend to choose your drink today, and drink it happily.", "اطلب من صديق أن يختار لك مشروبك اليوم، واشربه برضا."),
        unx("donate-item", "Find one thing you own but do not use, and pass it on to someone who will.", "اختر شيئًا تملكه ولا تستعمله وأعطه لمن سينتفع به."),
        unx("explore-shop", "Step into a local bookshop, grocer or cafe you have always walked past and look around.", "ادخل مكتبة أو بقالة أو مقهى محليًا طالما مررت به وتجوّل فيه."),
    )
}
