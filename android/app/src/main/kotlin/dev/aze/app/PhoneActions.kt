package dev.aze.app

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import dev.aze.tools.Tool
import dev.aze.types.ActionRequest

/**
 * Phone actions through public Android intents and APIs. None of these sends, calls or pays:
 * the last tap on anything that reaches another person stays with the user.
 * Run only through ToolExecutor.
 */
class PhoneActions(private val context: Context) {

    val tools: Map<String, Tool> = mapOf(
        "app.open" to Tool(::openApp),
        "settings.open" to Tool(::openSettings),
        "alarm.set" to Tool(::setAlarm),
        "timer.set" to Tool(::setTimer),
        "torch.set" to Tool(::setTorch),
        "dialer.open" to Tool(::openDialer),
        "draft.create" to Tool(::draft),
        "web.search" to Tool(::search),
        "maps.search" to Tool(::maps),
    )

    private fun ActionRequest.arg(name: String) = arguments.getValue(name).text

    private fun start(intent: Intent) = context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun view(uri: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))

    private fun openApp(request: ActionRequest): String {
        val wanted = request.arg("name")
        val manager = context.packageManager
        val launchable = manager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.loadLabel(manager).toString() to it.activityInfo.packageName }

        fun plain(s: String) = s.lowercase().filterNot { it.isWhitespace() }
        val key = plain(wanted)
        val match = launchable.firstOrNull { plain(it.first) == key }
            ?: launchable.filter { plain(it.first).startsWith(key) }.minByOrNull { it.first.length }
            ?: return "\"$wanted\" naam ka app nahi mila."
        val intent = manager.getLaunchIntentForPackage(match.second) ?: return "${match.first} khul nahi sakta."
        start(intent)
        return "${match.first} khol raha hoon."
    }

    private fun openSettings(request: ActionRequest): String {
        val action = when (request.arg("page")) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        start(Intent(action))
        return "Settings khol raha hoon."
    }

    private fun setAlarm(request: ActionRequest): String {
        val hour = request.arg("hour").toInt()
        val minute = request.arg("minute").toInt()
        start(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
        )
        return "Clock app ko %02d:%02d ka alarm bhej diya.".format(hour, minute)
    }

    private fun setTimer(request: ActionRequest): String {
        val seconds = request.arg("seconds").toInt()
        start(
            Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
        )
        return "Clock app ko %d:%02d ka timer bhej diya.".format(seconds / 60, seconds % 60)
    }

    private fun setTorch(request: ActionRequest): String {
        val on = request.arg("on").toBoolean()
        val cameras = context.getSystemService(CameraManager::class.java)
        val id = cameras.cameraIdList.firstOrNull {
            cameras.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "Is phone me torch nahi mili."
        cameras.setTorchMode(id, on)
        return if (on) "Torch on kar di." else "Torch band kar di."
    }

    private fun openDialer(request: ActionRequest): String {
        start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(request.arg("number")))))
        return "Dialer khol diya. Call button aap dabaiye."
    }

    private fun draft(request: ActionRequest): String {
        val number = request.arg("number")
        val body = request.arg("body")
        if (request.arg("app") == "whatsapp") {
            // WhatsApp links need a country code. A bare ten-digit number is taken as Indian.
            val full = number.removePrefix("+").let { if (it.length == 10) "91$it" else it }
            view("https://wa.me/$full?text=" + Uri.encode(body))
        } else {
            start(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", body))
        }
        return "Message likh diya. Bhejne ke liye Send aap dabaiye."
    }

    private fun search(request: ActionRequest): String {
        val query = Uri.encode(request.arg("query"))
        if (request.arg("site") == "youtube") {
            view("https://www.youtube.com/results?search_query=$query")
        } else {
            view("https://www.google.com/search?q=$query")
        }
        return "Search khol raha hoon."
    }

    private fun maps(request: ActionRequest): String {
        view("geo:0,0?q=" + Uri.encode(request.arg("query")))
        return "Maps khol raha hoon."
    }
}
