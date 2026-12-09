package kz.sdu.dormfix;

import kz.sdu.dormfix.moderation.ClaudeClassifier;
import kz.sdu.dormfix.moderation.ProfanityFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The word filter on its own: what it catches, the tricks it sees through, and what it must leave alone. */
class ProfanityFilterTest {

    private static boolean blocked(String text) {
        return ProfanityFilter.find(text).isPresent();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ты хуй",
            "пошёл нахуй отсюда",
            "это пиздец какой-то",
            "ну ты и мудак",
            "блять опять нет воды",
            "какая же ты сука",
            "заебали уже со своим краном",
            "ебанутый сосед",
            "пидор",
            "Иди ты на хер",
            "залупа",
            "fuck this dorm",
            "what the fuck",
            "you are a bitch",
            "this is bullshit",
            "he is an asshole",
            "stupid cunt",
            "motherfucker",
            "сикейін",
            "анаңды",
    })
    void catchesPlainObscenity(String text) {
        assertTrue(blocked(text), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ХУЙ",
            "Хуй",
            "хууууй",
            "пиииздец",
            "блятььь",
            "FUUUCK",
    })
    void ignoresCaseAndStretchedLetters(String text) {
        assertTrue(blocked(text), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "х у й",
            "х.у.й",
            "п и з д е ц",
            "f u c k",
            "b i t c h",
            "х-у-й",
    })
    void seesThroughSpacedOutLetters(String text) {
        assertTrue(blocked(text), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "х*й",
            "п#зда",
            "бл*ть",
            "f*ck",
            "sh*t",
            "еб*ть",
    })
    void seesThroughMaskedLetters(String text) {
        assertTrue(blocked(text), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "xуй",          // Latin x with Cyrillic letters
            "хyй",          // Latin y
            "пи3да",        // digit for з
            "6лять",        // digit for б
            "бляtь",
            "cука",
            "e6aть",
            "пиздeц",       // Latin e
            "п0хуй",
            "$ука",
    })
    void seesThroughLookAlikeLetters(String text) {
        assertTrue(blocked(text), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "blyat",
            "suka",
            "pizdec",
            "ebat",
            "nahuy",
            "pohuy",
            "xuy",
            "pidor",
            "mudak",
            "gandon",
    })
    void catchesRussianWrittenInLatin(String text) {
        assertTrue(blocked(text), text);
    }

    @Test
    void foldsKazakhLettersLikeRussianOnes() {
        assertTrue(blocked("қотақ"));
        assertTrue(blocked("сіктір бол"));
        assertTrue(blocked("амшық"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Здравствуйте, у меня в комнате течёт кран",
            "Прошу прислать электрика в комнату 214",
            "Спасибо большое, всё починили!",
            "Привет! Кто идёт на кухню?",
            "Купил мандарины и сухарики",
            "Записался на педикюр",
            "Ремонт скипидаром не закончился",
            "Ребята, подскажите, когда придёт сантехник",
            "Перебор с шумом на третьем этаже",
            "Не требуется замена лампы",
            "Что-то с обогревом, в комнате холодно",
            "оскорбление нужно проверить",
            "Хлеб купил",
            "Сегодня небо ясное",
            "Дорогой друг, помоги пожалуйста",
            "Дверь не закрывается, ключ не поворачивается",
            "Салем! Бүгін су жоқ",
            "Рахмет, жөндеп бердіңіздер",
            "The tap is leaking again, please send a plumber",
            "Thanks, the heating works now",
            "Scunthorpe is a town in England",
            "Class starts at nine, bring a notebook",
            "Hello from Niger and Nigeria",
            "My friend Huy is from Vietnam",
            "Mr. Slutsky teaches economics",
            "fire retardant paint on the door",
            "I love shiitake mushrooms",
            "Kotak bank has an office here",
            "assistant professor",
            "Wi-Fi in room 305 is slow",
    })
    void leavesNormalMessagesAlone(String text) {
        assertFalse(blocked(text), text);
    }

    @Test
    void emptyAndNullTextIsClean() {
        assertFalse(blocked(null));
        assertFalse(blocked(""));
        assertFalse(blocked("   "));
        assertFalse(blocked("***"));
        assertFalse(blocked("?!?!"));
    }

    @Test
    void aMaskAloneDoesNotMatchEveryWord() {
        assertFalse(blocked("**"));
        assertFalse(blocked("# # #"));
        assertFalse(blocked("*** ***"));
    }

    // ---------- reading the answer of the AI level ----------

    @Test
    void aiAnswerOkMeansAllowed() {
        assertTrue(ClaudeClassifier.parse("OK").isEmpty());
        assertTrue(ClaudeClassifier.parse("ok").isEmpty());
        assertTrue(ClaudeClassifier.parse("").isEmpty());
        assertTrue(ClaudeClassifier.parse(null).isEmpty());
    }

    @Test
    void aiAnswerBlockGivesTheCategory() {
        assertEquals("insult", ClaudeClassifier.parse("BLOCK: insult").orElseThrow());
        assertEquals("profanity", ClaudeClassifier.parse("block: Profanity").orElseThrow());
        assertEquals("threat", ClaudeClassifier.parse("BLOCK : threat\nbecause...").orElseThrow());
        assertEquals("other", ClaudeClassifier.parse("BLOCK").orElseThrow());
        assertEquals("other", ClaudeClassifier.parse("BLOCK: something unexpected").orElseThrow());
    }

    @Test
    void anUnexpectedAiAnswerLetsTheMessageThrough() {
        assertTrue(ClaudeClassifier.parse("I cannot help with that.").isEmpty());
        assertTrue(ClaudeClassifier.parse("Sure! Here is my verdict: BLOCK").isEmpty());
    }
}
