package com.anime.kb

import android.content.Context
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager

class KeyboardService : InputMethodService(), KeyCb {
    lateinit var root: Root
    var lastSpace = 0L

    override fun onCreateInputView(): View {
        root = Root(this)
        root.keys.cb = this
        return root
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        root.reload()
        val cls = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) root.keys.setLayer(1)
        else if (root.keys.layer != 0) root.keys.setLayer(0)
        val a = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        root.keys.relabelEnter(when (a) {
            EditorInfo.IME_ACTION_GO -> "Вперёд"
            EditorInfo.IME_ACTION_SEARCH -> "Найти"
            EditorInfo.IME_ACTION_SEND -> "Отпр."
            EditorInfo.IME_ACTION_NEXT -> "Далее"
            EditorInfo.IME_ACTION_DONE -> "Готово"
            else -> "ввод"
        })
        after()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        if (::root.isInitialized) root.pause()
    }

    override fun char(s: String) { currentInputConnection?.commitText(s, 1) }

    override fun back() {
        val ic = currentInputConnection ?: return
        val sel = ic.getSelectedText(0)
        if (sel.isNullOrEmpty()) ic.deleteSurroundingTextInCodePoints(1, 0) else ic.commitText("", 1)
    }

    override fun enter() {
        val ic = currentInputConnection ?: return
        val opt = currentInputEditorInfo?.imeOptions ?: 0
        val a = opt and EditorInfo.IME_MASK_ACTION
        val no = (opt and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (a != EditorInfo.IME_ACTION_NONE && a != EditorInfo.IME_ACTION_UNSPECIFIED && !no) ic.performEditorAction(a)
        else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }

    override fun space() {
        val ic = currentInputConnection ?: return
        val n = SystemClock.uptimeMillis()
        val b = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
        if (n - lastSpace < 400 && b.length == 2 && b[1] == ' ' && b[0].isLetterOrDigit()) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
        } else ic.commitText(" ", 1)
        lastSpace = n
    }

    override fun after() {
        val ic = currentInputConnection ?: return
        val ei = currentInputEditorInfo ?: return
        val k = root.keys
        if (k.shift != 2 && k.layer == 0 && root.p.getInt("acap", 1) == 1)
            k.setShift(if (ic.getCursorCapsMode(ei.inputType) != 0) 1 else 0)
    }

    override fun picker() {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }
}
