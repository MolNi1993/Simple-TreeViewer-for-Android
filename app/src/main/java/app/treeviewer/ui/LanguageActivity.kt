package app.treeviewer.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RadioGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import app.treeviewer.App
import app.treeviewer.DebugLog
import app.treeviewer.Lang
import app.treeviewer.Prefs
import app.treeviewer.R
import com.google.android.material.button.MaterialButton
import com.google.android.material.radiobutton.MaterialRadioButton

/**
 * GitHub-Ausgabe: Sprachwahl beim ersten Start nach der Installation (vorausgewählt: Englisch).
 * Ein Tipp auf eine Sprache stellt die Oberfläche sofort um; „Weiter“ öffnet die App.
 */
class LanguageActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        if (prefs.languageChosen) { openMain(); return }
        setContentView(R.layout.activity_language)

        val root = findViewById<View>(R.id.root)
        val bottom = findViewById<View>(R.id.bottomBar)
        val pad = bottom.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            bottom.updatePadding(bottom = pad + bars.bottom)
            insets
        }

        val group = findViewById<RadioGroup>(R.id.langGroup)
        val current = Lang.current(this)
        Lang.ALL.forEachIndexed { i, lang ->
            val rb = MaterialRadioButton(this).apply {
                id = View.generateViewId()
                text = lang.nativeName
                textSize = 18f
                minHeight = (52 * resources.displayMetrics.density).toInt()
                tag = lang.tag
                isChecked = lang.tag == current.tag
            }
            group.addView(rb, i)
        }
        group.setOnCheckedChangeListener { g, checkedId ->
            val tag = g.findViewById<View>(checkedId)?.tag as? String ?: return@setOnCheckedChangeListener
            if (tag != Lang.current(this).tag) Lang.apply(tag)   // Bildschirm erscheint sofort in der Sprache
        }
        findViewById<MaterialButton>(R.id.btnContinue).setOnClickListener {
            prefs.languageChosen = true
            DebugLog.i("First-start language confirmed: ${Lang.current(this).tag}")
            App.createChannels(this)
            openMain()
        }
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
