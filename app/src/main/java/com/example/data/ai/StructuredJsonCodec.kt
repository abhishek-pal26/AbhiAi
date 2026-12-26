package com.example.data.ai

import com.example.model.ArtifactItem
import com.example.model.ArtifactType
import com.example.model.StructuredAiResponse
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object StructuredJsonCodec {
    fun parse(jsonString: String): StructuredAiResponse? {
        return try {
            val root = JSONObject(jsonString)
            val title = root.optString("title").ifBlank { "Workspace Response" }
            val summary = root.optString("summary")
            val reasoning = root.optString("reasoning")
            val showReasoningByDefault = root.optBoolean("showReasoningByDefault", false)
            val followUpQuestion = root.optString("followUpQuestion")

            val artifacts = mutableListOf<ArtifactItem>()
            val artifactsArr = root.optJSONArray("artifacts")
            if (artifactsArr != null) {
                for (i in 0 until artifactsArr.length()) {
                    val obj = artifactsArr.optJSONObject(i) ?: continue
                    val headers = obj.optJSONArray("tableHeaders").toStringList()
                    val rows = mutableListOf<List<String>>()
                    val rowsArr = obj.optJSONArray("tableRows")
                    if (rowsArr != null) {
                        for (r in 0 until rowsArr.length()) {
                            val rowArr = rowsArr.optJSONArray(r) ?: continue
                            rows.add(rowArr.toStringList())
                        }
                    }
                    val checklist = obj.optJSONArray("checklistItems").toStringList()
                    artifacts.add(
                        ArtifactItem(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            type = ArtifactType.fromKey(obj.optString("type")),
                            title = obj.optString("title").ifBlank { "Output ${i + 1}" },
                            language = obj.optString("language"),
                            content = obj.optString("content"),
                            tableHeaders = headers,
                            tableRows = rows,
                            checklistItems = checklist
                        )
                    )
                }
            }

            if (summary.isBlank() && artifacts.isEmpty()) return null
            StructuredAiResponse(
                title = title,
                summary = summary,
                reasoning = reasoning,
                showReasoningByDefault = showReasoningByDefault,
                followUpQuestion = followUpQuestion,
                artifacts = artifacts
            )
        } catch (_: Exception) {
            null
        }
    }

    fun toJson(response: StructuredAiResponse): String {
        val root = JSONObject()
        root.put("title", response.title)
        root.put("summary", response.summary)
        root.put("reasoning", response.reasoning)
        root.put("showReasoningByDefault", response.showReasoningByDefault)
        root.put("followUpQuestion", response.followUpQuestion)

        val artifactsArr = JSONArray()
        response.artifacts.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("type", item.type.key)
            obj.put("title", item.title)
            obj.put("language", item.language)
            obj.put("content", item.content)
            obj.put("tableHeaders", JSONArray(item.tableHeaders))
            val rowsArr = JSONArray()
            item.tableRows.forEach { row -> rowsArr.put(JSONArray(row)) }
            obj.put("tableRows", rowsArr)
            obj.put("checklistItems", JSONArray(item.checklistItems))
            artifactsArr.put(obj)
        }
        root.put("artifacts", artifactsArr)
        return root.toString()
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until length()) {
            val v = optString(i)
            if (v.isNotEmpty()) list.add(v)
        }
        return list
    }
}
