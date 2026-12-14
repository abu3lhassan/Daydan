package com.abu3lhassan.daydan.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abu3lhassan.daydan.appVersionName
import com.abu3lhassan.daydan.ui.DaydanText

/** About text approved by Ali (master prompt 12.4), shown exactly. */
object AboutText {
    const val TITLE_AR = "دَيْدَن"
    val BODY_AR = listOf(
        "دَيْدَن تطبيقٌ يوميٌّ خدميٌّ واجتماعيٌّ للمؤمنين من أتباع مذهب أهل البيت عليهم السلام، الشيعة الإمامية الاثني عشرية. يجمع في مكانٍ واحدٍ ما يحتاجه المؤمن في يومه: التقويم الهجري الذي تضبطه بنفسك وفق ما يعلنه مرجعك، والمناسبات الدينية، والتذكيرات والمهام والملاحظات، والعدّ التنازلي للأيام المنتظرة، وحفظ الأماكن والدعوات ومشاركتها مع الأهل والأصدقاء.",
        "يعمل دَيْدَن دون اتصالٍ بالإنترنت في كل ما هو أساسي، ولا يعرض إعلانات، ولا يجمع أيّ بياناتٍ عنك. تبقى بياناتك على جهازك، ويمكنك نسخها احتياطيًّا ونقلها متى شئت.",
        "الدَّيْدَن في اللغة: العادة والدأب. نسأل الله أن يجعله عونًا على عادات الخير.",
    )
    const val CREDIT_AR = "فكرة وتطوير: المهندس علي حسين الحنابي"
    const val CREDIT_EN = "Idea and development: Eng. Ali Hussain Al-Hanabi"
    const val TITLE_EN = "Daydan"
    val BODY_EN = listOf(
        "Daydan is a daily service and social app for Twelver Shia believers, followers of the school of Ahl al-Bayt. It brings together what a believer needs each day: a Hijri calendar you set to your marja's announcements, religious occasions, reminders, tasks and notes, countdowns to the days you are waiting for, and saving and sharing places and invitations with family and friends.",
        "Daydan works offline for everything essential, shows no ads and collects no data about you. Your data stays on your device, and you can back it up and move it whenever you like.",
        "\"Daydan\" means habit, a steady practice. May it help you keep good habits.",
    )
    /** Privacy statement: what each permission is for. Kept in step with the manifest; the same text goes in the store listing. */
    val PRIVACY_AR = listOf(
        "الإنترنت: يتصل دَيْدَن لأمرين فقط: تنزيل تقويم جمعية الفلك بالقطيف مرة في الأسبوع لبدايات الشهور، وفتح رابط قوقل ماب حين تطلب ذلك لتحديد مدينتك (يُرسَل الرابط نفسه إلى قوقل لا غير). لا يرسل بياناتك إلى أيّ جهة، ولا يحتوي على إعلانات أو أدوات تتبّع أو تحليلات.",
        "الموقع: يُطلب موقعك مرة واحدة فقط عند ضغطك «حدّد موقعي بالـGPS»، لحساب المغرب ومواقيت الصلاة والقبلة. يُحفظ اسم المدينة وإحداثياتها على جهازك فقط.",
        "التقويم: يقرأ دَيْدَن تقويمات جوالك أو يضيف إليها مواعيده فقط إذا فعّلت ذلك من الإعدادات. المزامنة مع حساب قوقل يتولاها نظام أندرويد نفسه.",
        "التنبيهات والمنبّهات: تُستخدم لتذكيراتك وتنبيه الأذان والعدّ التنازلي في وقتها بالضبط.",
        "النسخ الاحتياطي: يُحفظ في ملف تختاره أنت، وقد ينسخه أندرويد إلى حسابك في قوقل إذا كان النسخ الاحتياطي مفعّلًا في جوالك.",
        "البصمة: يتحقق منها نظام أندرويد لفتح القفل، ولا يصل دَيْدَن إلى بصمتك.",
    )
    val PRIVACY_EN = listOf(
        "Internet: Daydan goes online for two things only: downloading the Qatif Astronomy Society calendar once a week for month starts, and opening a Google Maps link when you ask, to set your city (just that link is sent to Google). It sends your data to no one, and has no ads, trackers or analytics.",
        "Location: your location is asked for once, only when you tap \"Use my GPS location\", to work out maghrib, prayer times and the qibla. The city name and coordinates stay on your device.",
        "Calendar: Daydan reads your phone's calendars or adds its own dates to them only if you turn this on in Settings. Syncing with your Google account is done by Android itself.",
        "Notifications and alarms: used to deliver your reminders, adhan alerts and countdowns on time.",
        "Backup: saved to a file you choose; Android may also copy it to your Google account if backup is on for your phone.",
        "Fingerprint: checked by Android to unlock the app; Daydan never sees it.",
    )
}

@Composable
fun AboutScreen(arabic: Boolean) {
    val context = LocalContext.current
    var licences by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Arabic first, then English
        Text(AboutText.TITLE_AR, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        AboutText.BODY_AR.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        Text(AboutText.TITLE_EN, style = MaterialTheme.typography.headlineSmall.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp).fillMaxWidth())
        // English stays left-to-right inside the Arabic layout, so its punctuation lands where it belongs
        AboutText.BODY_EN.forEach { Text(it, style = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr), modifier = Modifier.fillMaxWidth()) }
        Text(DaydanText.t(arabic, AboutText.CREDIT_AR, AboutText.CREDIT_EN), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = com.abu3lhassan.daydan.ui.goldInk(), modifier = Modifier.padding(top = 12.dp))
        Text(DaydanText.t(arabic, "الإصدار ", "Version ") + appVersionName(context), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
        Text(DaydanText.t(arabic, "الخصوصية", "Privacy"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        (if (arabic) AboutText.PRIVACY_AR else AboutText.PRIVACY_EN).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        TextButton(onClick = { licences = !licences }, Modifier.heightIn(min = 48.dp)) { Text(DaydanText.t(arabic, "التراخيص", "Licences")) }
        if (licences) {
            Text(
                DaydanText.t(arabic,
                    "ZXing (رموز QR): رخصة Apache 2.0.\nمكتبات AndroidX وJetpack Compose: رخصة Apache 2.0.\nKotlin: رخصة Apache 2.0.\nخط Amiri للعناوين: رخصة SIL Open Font License 1.1، نصّها أدناه.",
                    "ZXing (QR codes): Apache License 2.0.\nAndroidX and Jetpack Compose libraries: Apache License 2.0.\nKotlin: Apache License 2.0.\nAmiri font (titles): SIL Open Font License 1.1, full text below."),
                style = MaterialTheme.typography.bodyMedium
            )
            // the OFL asks that its text travel with the font
            val ofl = remember { context.resources.openRawResource(com.abu3lhassan.daydan.R.raw.amiri_ofl).bufferedReader().use { it.readText() } }
            Text(ofl, style = MaterialTheme.typography.bodySmall.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp).fillMaxWidth())
        }
    }
}
