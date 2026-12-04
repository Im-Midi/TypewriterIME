package io.github.immidi.typewriterime.model

import io.github.immidi.typewriterime.engine.InputMode
import io.github.immidi.typewriterime.engine.KeyboardPage

object KeyboardLayouts {

    private val numberRow: List<KeySpec> = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0").mapIndexed { idx, d ->
        KeySpec(
            id = "num_$d",
            label = d,
            action = KeyAction.DIRECT_TEXT,
            charValue = d[0],
            shape = KeyShape.CIRCLE,
            weight = 1f,
            rodColumnHint = (idx + 0.5f) / 10f
        )
    }

    private val qwertyRow1: List<KeySpec> = listOf(
        Triple("Q", "1", 'q'), Triple("W", "2", 'w'), Triple("E", "3", 'e'),
        Triple("R", "4", 'r'), Triple("T", "5", 't'), Triple("Y", "6", 'y'),
        Triple("U", "7", 'u'), Triple("I", "8", 'i'), Triple("O", "9", 'o'),
        Triple("P", "0", 'p')
    ).mapIndexed { i, (lbl, up, ch) ->
        KeySpec("k_$lbl", lbl, subLabel = up, swipeUpText = up, action = KeyAction.CHAR, charValue = ch, shape = KeyShape.CIRCLE, rodColumnHint = (i + 0.5f) / 10f)
    }

    private val qwertyRow2: List<KeySpec> = listOf(
        Triple("A", "@", 'a'), Triple("S", "#", 's'), Triple("D", "¥", 'd'),
        Triple("F", "%", 'f'), Triple("G", "&", 'g'), Triple("H", "-", 'h'),
        Triple("J", "+", 'j'), Triple("K", "(", 'k'), Triple("L", ")", 'l')
    ).mapIndexed { i, (lbl, up, ch) ->
        KeySpec("k_$lbl", lbl, subLabel = up, swipeUpText = up, action = KeyAction.CHAR, charValue = ch, shape = KeyShape.CIRCLE, rodColumnHint = (i + 1.0f) / 10f)
    }

    private val qwertyRow3: List<KeySpec> = buildList {
        add(KeySpec("k_shift", "⇧", action = KeyAction.SHIFT, shape = KeyShape.STADIUM_PILL, weight = 1.42f, rodColumnHint = 0.06f))
        val letters = listOf(
            Triple("Z", "!", 'z'), Triple("X", "\"", 'x'), Triple("C", "'", 'c'),
            Triple("V", ":", 'v'), Triple("B", ";", 'b'), Triple("N", ",", 'n'),
            Triple("M", ".", 'm')
        )
        letters.forEachIndexed { i, (lbl, up, ch) ->
            add(KeySpec("k_$lbl", lbl, subLabel = up, swipeUpText = up, action = KeyAction.CHAR, charValue = ch, shape = KeyShape.CIRCLE, weight = 1f, rodColumnHint = (i + 1.9f) / 10f))
        }
        add(KeySpec("k_backspace", "⌫", action = KeyAction.BACKSPACE, shape = KeyShape.STADIUM_PILL, weight = 1.42f, isAccentRed = true, rodColumnHint = 0.94f))
    }

    private val qwertyRow4: List<KeySpec> = listOf(
        KeySpec("k_123", "123", action = KeyAction.MODE_SYMBOLS, shape = KeyShape.STADIUM_PILL, weight = 1.42f, rodColumnHint = 0.08f),
        KeySpec("k_emoji", "😊", swipeUpText = ",", action = KeyAction.EMOJI_PANEL, shape = KeyShape.CIRCLE, weight = 1.02f, rodColumnHint = 0.20f),
        KeySpec("k_space", "", action = KeyAction.SPACE, shape = KeyShape.STADIUM_PILL, weight = 4.95f, rodColumnHint = 0.50f),
        KeySpec("k_enter", "⏎", action = KeyAction.ENTER, shape = KeyShape.STADIUM_PILL, weight = 2.45f, rodColumnHint = 0.88f)
    )

    // Retro 9-Key T9 (Cash-register wide mechanical keys)
    private fun t9Rows(): List<List<KeySpec>> = listOf(
        listOf(
            KeySpec("t9_1", "，。？", subLabel = "1", swipeUpText = "1", action = KeyAction.DIRECT_TEXT, charValue = ',', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.22f),
            KeySpec("t9_2", "ABC", subLabel = "2", swipeUpText = "2", action = KeyAction.T9_DIGIT, charValue = '2', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.46f),
            KeySpec("t9_3", "DEF", subLabel = "3", swipeUpText = "3", action = KeyAction.T9_DIGIT, charValue = '3', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.70f),
            KeySpec("t9_bs", "⌫", action = KeyAction.BACKSPACE, shape = KeyShape.STADIUM_PILL, weight = 0.92f, isAccentRed = true, rodColumnHint = 0.90f)
        ),
        listOf(
            KeySpec("t9_4", "GHI", subLabel = "4", swipeUpText = "4", action = KeyAction.T9_DIGIT, charValue = '4', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.22f),
            KeySpec("t9_5", "JKL", subLabel = "5", swipeUpText = "5", action = KeyAction.T9_DIGIT, charValue = '5', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.46f),
            KeySpec("t9_6", "MNO", subLabel = "6", swipeUpText = "6", action = KeyAction.T9_DIGIT, charValue = '6', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.70f),
            KeySpec("t9_clr", "清空", action = KeyAction.CLEAR_ALL, shape = KeyShape.STADIUM_PILL, weight = 0.92f, rodColumnHint = 0.90f)
        ),
        listOf(
            KeySpec("t9_7", "PQRS", subLabel = "7", swipeUpText = "7", action = KeyAction.T9_DIGIT, charValue = '7', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.22f),
            KeySpec("t9_8", "TUV", subLabel = "8", swipeUpText = "8", action = KeyAction.T9_DIGIT, charValue = '8', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.46f),
            KeySpec("t9_9", "WXYZ", subLabel = "9", swipeUpText = "9", action = KeyAction.T9_DIGIT, charValue = '9', shape = KeyShape.ROUNDED_SQUARE, weight = 1f, rodColumnHint = 0.70f),
            KeySpec("t9_sep", "分词", action = KeyAction.T9_APOSTROPHE, shape = KeyShape.STADIUM_PILL, weight = 0.92f, rodColumnHint = 0.90f)
        ),
        listOf(
            KeySpec("t9_123", "123", action = KeyAction.MODE_SYMBOLS, shape = KeyShape.STADIUM_PILL, weight = 0.92f, rodColumnHint = 0.14f),
            KeySpec("t9_emoji", "😊", action = KeyAction.EMOJI_PANEL, shape = KeyShape.CIRCLE, weight = 0.72f, rodColumnHint = 0.30f),
            KeySpec("t9_space", "", action = KeyAction.SPACE, shape = KeyShape.STADIUM_PILL, weight = 1.65f, rodColumnHint = 0.56f),
            KeySpec("t9_enter", "⏎", action = KeyAction.ENTER, shape = KeyShape.STADIUM_PILL, weight = 1.15f, rodColumnHint = 0.88f)
        )
    )

    private fun symbolPrimaryRows(isChinese: Boolean): List<List<KeySpec>> {
        val r2Syms = if (isChinese) listOf("-", "/", "：", "；", "（", "）", "¥", "@", "“", "”")
        else listOf("-", "/", ":", ";", "(", ")", "$", "&", "@", "\"")
        val r3Syms = if (isChinese) listOf("。", "，", "、", "？", "！", "…", "~")
        else listOf(".", ",", "?", "!", "'", "_", "-")
        return listOf(
            numberRow,
            r2Syms.mapIndexed { i, s -> KeySpec("s2_$i", s, action = KeyAction.DIRECT_TEXT, shape = KeyShape.CIRCLE, rodColumnHint = (i + 0.5f) / 10f) },
            buildList {
                add(KeySpec("s_more", "#+=", action = KeyAction.MODE_SYMBOLS_MORE, shape = KeyShape.STADIUM_PILL, weight = 1.42f, rodColumnHint = 0.08f))
                r3Syms.forEachIndexed { i, s ->
                    add(KeySpec("s3_$i", s, action = KeyAction.DIRECT_TEXT, shape = KeyShape.CIRCLE, weight = 1f, rodColumnHint = (i + 1.9f) / 10f))
                }
                add(KeySpec("s_bs", "⌫", action = KeyAction.BACKSPACE, shape = KeyShape.STADIUM_PILL, weight = 1.42f, isAccentRed = true, rodColumnHint = 0.94f))
            },
            listOf(
                KeySpec("s_abc", "ABC", action = KeyAction.MODE_MAIN, shape = KeyShape.STADIUM_PILL, weight = 1.42f, rodColumnHint = 0.08f),
                KeySpec("s_emoji", "😊", action = KeyAction.EMOJI_PANEL, shape = KeyShape.CIRCLE, weight = 1.02f, rodColumnHint = 0.20f),
                KeySpec("s_space", "", action = KeyAction.SPACE, shape = KeyShape.STADIUM_PILL, weight = 4.95f, rodColumnHint = 0.50f),
                KeySpec("s_enter", "⏎", action = KeyAction.ENTER, shape = KeyShape.STADIUM_PILL, weight = 2.45f, rodColumnHint = 0.88f)
            )
        )
    }

    private fun symbolSecondaryRows(): List<List<KeySpec>> {
        val r1 = listOf("[", "]", "{", "}", "#", "%", "^", "*", "+", "=")
        val r2 = listOf("_", "\\", "|", "~", "<", ">", "€", "£", "·", "•")
        val r3 = listOf("《", "》", "【", "】", "「", "」", "—")
        return listOf(
            r1.mapIndexed { i, s -> KeySpec("m1_$i", s, action = KeyAction.DIRECT_TEXT, shape = KeyShape.CIRCLE, rodColumnHint = (i + 0.5f) / 10f) },
            r2.mapIndexed { i, s -> KeySpec("m2_$i", s, action = KeyAction.DIRECT_TEXT, shape = KeyShape.CIRCLE, rodColumnHint = (i + 0.5f) / 10f) },
            buildList {
                add(KeySpec("m_123", "123", action = KeyAction.MODE_SYMBOLS, shape = KeyShape.STADIUM_PILL, weight = 1.42f, rodColumnHint = 0.08f))
                r3.forEachIndexed { i, s ->
                    add(KeySpec("m3_$i", s, action = KeyAction.DIRECT_TEXT, shape = KeyShape.CIRCLE, weight = 1f, rodColumnHint = (i + 1.9f) / 10f))
                }
                add(KeySpec("m_bs", "⌫", action = KeyAction.BACKSPACE, shape = KeyShape.STADIUM_PILL, weight = 1.42f, isAccentRed = true, rodColumnHint = 0.94f))
            },
            listOf(
                KeySpec("m_abc", "ABC", action = KeyAction.MODE_MAIN, shape = KeyShape.STADIUM_PILL, weight = 1.42f, rodColumnHint = 0.08f),
                KeySpec("m_emoji", "😊", action = KeyAction.EMOJI_PANEL, shape = KeyShape.CIRCLE, weight = 1.02f, rodColumnHint = 0.20f),
                KeySpec("m_space", "", action = KeyAction.SPACE, shape = KeyShape.STADIUM_PILL, weight = 4.95f, rodColumnHint = 0.50f),
                KeySpec("m_enter", "⏎", action = KeyAction.ENTER, shape = KeyShape.STADIUM_PILL, weight = 2.45f, rodColumnHint = 0.88f)
            )
        )
    }

    fun rowsFor(mode: InputMode, page: KeyboardPage, showNumberRow: Boolean): List<List<KeySpec>> {
        return when (page) {
            KeyboardPage.SYMBOLS_PRIMARY -> symbolPrimaryRows(mode.isChinese)
            KeyboardPage.SYMBOLS_SECONDARY -> symbolSecondaryRows()
            KeyboardPage.MAIN -> {
                if (mode.isT9) {
                    t9Rows()
                } else {
                    buildList {
                        if (showNumberRow) add(numberRow)
                        add(qwertyRow1)
                        add(qwertyRow2)
                        add(qwertyRow3)
                        add(qwertyRow4)
                    }
                }
            }
        }
    }

    val EMOJI_CATEGORIES: List<Pair<String, List<String>>> = listOf(
        "常用" to listOf(
            "😀", "😄", "😁", "😂", "🤣", "😊", "😉", "😍", "🥰", "😘", "😎", "🤩",
            "🤔", "😅", "😭", "🥹", "😤", "🤯", "🥳", "😴", "👍", "👏", "🙌", "🤝",
            "🙏", "💪", "✨", "🔥", "❤️", "🎉", "☕", "⌨️", "📝", "🎵", "🌙", "☀️"
        ),
        "颜文字" to listOf(
            "(・ω・)", "(｡•̀ᴗ-)✧", "(つ´ω`)つ", "٩(ˊᗜˋ*)و", "(´∀｀*)", "(๑•̀ㅂ•́)و✧",
            "(╥﹏╥)", "(╯°□°）╯︵ ┻━┻", "¯\\_(ツ)_/¯", "( ˘ ³˘)♥", "(¬‿¬)", "(*^▽^*)",
            "(⊙_⊙;)", "ヾ(≧▽≦*)o", "(づ￣ 3￣)づ", "(=^･ω･^=)"
        ),
        "符号" to listOf(
            "★", "☆", "✦", "✧", "●", "○", "◆", "◇", "→", "←", "↑", "↓",
            "✓", "✕", "※", "§", "¶", "©", "®", "™", "℃", "℉", "±", "×", "÷", "≈", "≠", "∞"
        )
    )
}
