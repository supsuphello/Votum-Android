package votum

import org.json.JSONArray
import org.json.JSONObject

class Poll(private val data: JSONObject) {
    constructor(question: String, options: List<String>) : this(JSONObject().apply {
        require(question.isNotBlank() && question.length <= 160) { "Проверьте вопрос" }
        require(options.size in 2..6 && options.all { it.isNotBlank() && it.length <= 70 }) {
            "Введите от 2 до 6 вариантов"
        }
        require(options.distinctBy { it.lowercase() }.size == options.size) { "Варианты повторяются" }
        put("question", question)
        put("options", JSONArray(options))
        put("counts", JSONArray(options.map { 0 }))
        put("voters", JSONObject())
    })

    fun vote(index: Int, voter: String) {
        val counts = data.getJSONArray("counts")
        val voters = data.getJSONObject("voters")
        require(index in 0 until counts.length()) { "Выберите вариант" }
        require(!voters.has(voter)) { "Вы уже голосовали" }
        voters.put(voter, index)
        counts.put(index, counts.getInt(index) + 1)
    }

    fun result(code: String, voter: String) = JSONObject().apply {
        put("code", code)
        put("question", data.getString("question"))
        put("options", data.getJSONArray("options"))
        put("counts", data.getJSONArray("counts"))
        put("choice", data.getJSONObject("voters").optInt(voter, -1))
    }

    fun save() = data.toString()
}
