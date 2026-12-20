package dev.wikihub

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** One entry per project in Android's text selection popover. */
abstract class ProcessText(private val service: Service) : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_SERVICE, service.name)
                    .putExtra(MainActivity.EXTRA_TEXT, text)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        finish()
    }
}

class ProcessWikipedia : ProcessText(Service.WIKIPEDIA)

class ProcessWiktionary : ProcessText(Service.WIKTIONARY)

class ProcessWikisource : ProcessText(Service.WIKISOURCE)

class ProcessCommons : ProcessText(Service.COMMONS)
