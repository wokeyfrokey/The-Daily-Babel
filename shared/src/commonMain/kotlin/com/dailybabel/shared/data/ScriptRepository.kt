package com.dailybabel.shared.data

import app.cash.sqldelight.db.SqlDriver
import com.dailybabel.shared.data.internal.getIntOr
import com.dailybabel.shared.data.internal.getStringOr
import com.dailybabel.shared.data.internal.runQuery
import com.dailybabel.shared.data.model.ScriptCharacter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * `script_characters` access (kana grid + KanjiVG stroke geometry).
 *
 * Backed by the frozen M1 schema; `stroke_paths_json` is handed to
 * `SvgPathSampler` at render time.
 */
class ScriptRepository(private val driver: SqlDriver) : ScriptCatalogStore {

    override suspend fun characters(
        scriptType: String,
        languageCode: String,
    ): List<ScriptCharacter> = withContext(Dispatchers.Default) {
        driver.runQuery(
            sql = SELECT_BY_SCRIPT_TYPE,
            parameters = 2,
            binders = {
                bindString(0, languageCode)
                bindString(1, scriptType)
            },
        ) { cursor ->
            ScriptCharacter(
                languageCode = cursor.getStringOr(0),
                literal = cursor.getStringOr(1),
                scriptType = cursor.getStringOr(2),
                grade = cursor.getLong(3)?.toInt(),
                acceptedStrokeCount = cursor.getIntOr(4),
                classicalRadical = cursor.getLong(5)?.toInt(),
                targetLevel = cursor.getStringOr(6),
                strokePathsJson = cursor.getStringOr(7),
            )
        }
    }

    override suspend fun character(
        literal: String,
        languageCode: String,
    ): ScriptCharacter? = withContext(Dispatchers.Default) {
        driver.runQuery(
            sql = SELECT_ONE,
            parameters = 2,
            binders = {
                bindString(0, languageCode)
                bindString(1, literal)
            },
        ) { cursor ->
            ScriptCharacter(
                languageCode = cursor.getStringOr(0),
                literal = cursor.getStringOr(1),
                scriptType = cursor.getStringOr(2),
                grade = cursor.getLong(3)?.toInt(),
                acceptedStrokeCount = cursor.getIntOr(4),
                classicalRadical = cursor.getLong(5)?.toInt(),
                targetLevel = cursor.getStringOr(6),
                strokePathsJson = cursor.getStringOr(7),
            )
        }.firstOrNull()
    }

    private companion object {
        const val SELECT_COLUMNS =
            "SELECT language_code, character_literal, script_type, grade, " +
                "accepted_stroke_count, classical_radical, target_level, stroke_paths_json " +
                "FROM script_characters"

        const val SELECT_BY_SCRIPT_TYPE = "$SELECT_COLUMNS " +
            "WHERE language_code = ? AND script_type = ? ORDER BY character_literal"

        const val SELECT_ONE = "$SELECT_COLUMNS " +
            "WHERE language_code = ? AND character_literal = ? LIMIT 1"
    }
}
