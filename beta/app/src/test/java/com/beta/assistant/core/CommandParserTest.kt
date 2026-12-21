package com.beta.assistant.core

import com.beta.assistant.core.Command.Level
import com.beta.assistant.core.Command.Target
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommandParserTest {
    private fun p(s: String) = CommandParser.parse(s)

    @Test fun calls() {
        assertEquals(Command.Call("rahul"), p("Hey beta Rahul ko call karo"))
        assertEquals(Command.Call("mummy"), p("mummy ko phone lagao"))
        assertEquals(Command.Call("राहुल"), p("राहुल को कॉल करो"))
        assertEquals(Command.Call("papa"), p("call papa"))
        assertEquals(Command.Call("9876543210"), p("9876543210 pe call karo"))
        assertEquals(Command.Call("मम्मी"), p("मम्मी से बात कराओ"))
    }

    @Test fun messages() {
        assertEquals(Command.Sms("rahul", "main 10 minute mein aa raha hoon"), p("Rahul ko message bhejo ki main 10 minute mein aa raha hoon"))
        assertEquals(Command.WhatsApp("priya", "kal milte hain"), p("Priya ko WhatsApp karo ki kal milte hain"))
        assertEquals(Command.Sms("राहुल", "मैं आ रहा हूं"), p("राहुल को मैसेज भेजो कि मैं आ रहा हूं"))
        assertEquals(Command.WhatsApp("bhai", "khana kha liya"), p("bhai ko whatsapp bhejo khana kha liya"))
        assertEquals(Command.Sms("amit", "running late"), p("send message to Amit saying running late"))
        assertEquals(Command.ReadMessages, p("mere messages padho"))
        assertEquals(Command.ReadMessages, p("नए मैसेज सुनाओ"))
    }

    @Test fun toggles() {
        assertEquals(Command.Toggle(Target.WIFI, true), p("wifi on karo"))
        assertEquals(Command.Toggle(Target.WIFI, false), p("वाईफाई बंद करो"))
        assertEquals(Command.Toggle(Target.BLUETOOTH, true), p("bluetooth chalu karo"))
        assertEquals(Command.Toggle(Target.BLUETOOTH, false), p("ब्लूटूथ ऑफ कर दो"))
        assertEquals(Command.Toggle(Target.FLASHLIGHT, true), p("torch jalao"))
        assertEquals(Command.Toggle(Target.MOBILE_DATA, false), p("mobile data band karo"))
        assertEquals(Command.Toggle(Target.HOTSPOT, true), p("hotspot on kar do"))
        assertEquals(Command.Toggle(Target.AIRPLANE, true), p("flight mode on karo"))
        assertEquals(Command.Toggle(Target.DND, true), p("silent mode on karo"))
        assertEquals(Command.Toggle(Target.LOCATION, false), p("location off"))
    }

    @Test fun levels() {
        assertEquals(Command.Volume(Level.Up), p("awaaz badhao"))
        assertEquals(Command.Volume(Level.Down), p("आवाज़ कम करो"))
        assertEquals(Command.Volume(Level.Percent(50)), p("volume 50 percent karo"))
        assertEquals(Command.Volume(Level.Max), p("volume full karo"))
        assertEquals(Command.Volume(Level.Mute), p("phone mute karo"))
        assertEquals(Command.Brightness(Level.Down), p("brightness kam karo"))
        assertEquals(Command.Brightness(Level.Max), p("ब्राइटनेस फुल कर दो"))
    }

    @Test fun timeThings() {
        assertEquals(Command.Alarm(6, 0), p("subah 6 baje ka alarm lagao"))
        assertEquals(Command.Alarm(19, 30), p("shaam 7:30 ka alarm"))
        assertEquals(Command.Alarm(5, 30), p("सुबह साढ़े 5 बजे जगा देना"))
        assertEquals(Command.Timer(300), p("5 minute ka timer lagao"))
        assertEquals(Command.Timer(3600), p("1 ghante ka timer"))
        assertEquals(Command.Time, p("kitne baje hain"))
        assertEquals(Command.Battery, p("battery kitni hai"))
        assertEquals(Command.Date, p("आज क्या तारीख है"))
    }

    @Test fun systemAndApps() {
        assertEquals(Command.Wallpaper, p("wallpaper badlo"))
        assertEquals(Command.Wallpaper, p("वॉलपेपर बदल दो"))
        assertEquals(Command.Global(Command.GlobalAction.SCREENSHOT), p("screenshot lo"))
        assertEquals(Command.Global(Command.GlobalAction.LOCK), p("phone lock karo"))
        assertEquals(Command.OpenApp("instagram"), p("Instagram kholo"))
        assertEquals(Command.OpenApp("यूट्यूब"), p("यूट्यूब खोलो"))
        assertEquals(Command.OpenApp("camera"), p("open camera"))
        assertEquals(Command.Media(Command.MediaAction.PLAY), p("gaana chalao"))
        assertEquals(Command.Media(Command.MediaAction.NEXT), p("agla gaana"))
        assertEquals(Command.AnswerCall, p("call uthao"))
        assertEquals(Command.EndCall, p("call kaat do"))
        assertEquals(Command.Cancel, p("rehne do"))
        assertEquals(Command.Help, p("tum kya kar sakte ho"))
    }

    @Test fun fuzzyNames() {
        assertTrue(Text.similarity("राहुल", "Rahul") > 0.8, "rahul")
        assertTrue(Text.similarity("व्हाट्सएप", "WhatsApp") > 0.7, "whatsapp")
        assertTrue(Text.similarity("यूट्यूब", "YouTube") > 0.7, "youtube")
        assertTrue(Text.similarity("इंस्टाग्राम", "Instagram") > 0.7, "instagram")
        assertTrue(Text.similarity("मम्मी", "Mummy") > 0.8, "mummy")
        assertTrue(Text.similarity("rahul", "priya") < 0.5, "different names")
    }

    @Test fun mishearings() {
        // What the offline model typically produces when words get dropped
        assertEquals(Command.Toggle(Command.Target.WIFI, null), p("वाईफाई"))
        assertEquals(Command.Toggle(Command.Target.MOBILE_DATA, null), p("मोबाइल डाटा"))
        assertEquals(Command.Timer(0), p("टाइमर लगाओ"))
        assertEquals(Command.ReadMessages, p("मेरे मैसेज को"))
        assertEquals(Command.ReadMessages, p("koi naya message aaya"))
        assertTrue(p("wifi ka password kya hai") !is Command.Toggle, "question about wifi is not a toggle")
        assertTrue(p("mummy ko message bhejo ki mere message dekho") is Command.Sms, "sending still wins")
    }

    @Test fun foundOnEmulator() {
        assertEquals(Command.Brightness(Command.Level.Percent(20)), p("brightness 20"))
        assertEquals(Command.Volume(Command.Level.Percent(70)), p("आवाज़ 70 कर दो"))
        assertEquals(Command.Toggle(Command.Target.DND, true), p("साइलेंट कर दो"))
        assertEquals(Command.Toggle(Command.Target.DND, true), p("phone silent karo"))
        assertEquals(Command.Toggle(Command.Target.DND, false), p("DND band karo"))
    }

    @Test fun followUpAnswers() {
        assertEquals(true, Answers.yesNo("haan bhej do"))
        assertEquals(true, Answers.yesNo("हाँ भेज दो"))
        assertEquals(true, Answers.yesNo("ok"))
        assertEquals(false, Answers.yesNo("nahi mat bhejo"))
        assertEquals(false, Answers.yesNo("नहीं"))
        assertEquals(null, Answers.yesNo("kal milte hain"), "unclear")
        assertEquals(2, Answers.choice("doosra wala"))
        assertEquals(1, Answers.choice("पहला"))
        assertEquals(3, Answers.choice("number 3"))
        assertEquals(2, Answers.choice("दो"))
    }
}
