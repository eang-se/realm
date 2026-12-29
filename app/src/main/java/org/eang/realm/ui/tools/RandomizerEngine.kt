package org.eang.realm.ui.tools

import kotlin.random.Random

object RandomizerEngine {

    fun drawIntegers(
        min: Int,
        max: Int,
        count: Int,
        unique: Boolean,
        random: Random = Random.Default
    ): Result<List<Int>> {
        if (min > max) return Result.failure(IllegalArgumentException("最小值不能大于最大值"))
        if (count <= 0) return Result.failure(IllegalArgumentException("生成数量须大于 0"))
        if (count > 200) return Result.failure(IllegalArgumentException("单次最多生成 200 个"))

        val rangeSize = max.toLong() - min.toLong() + 1L
        if (unique && count.toLong() > rangeSize) {
            return Result.failure(IllegalArgumentException("不重复抽号数量不能超过区间总数"))
        }

        if (!unique) {
            val list = List(count) { random.nextLong(min.toLong(), max.toLong() + 1L).toInt() }
            return Result.success(list)
        }

        val picked = LinkedHashSet<Int>(count)
        if (rangeSize <= 20000L && count > rangeSize / 2) {
            val pool = (min..max).toMutableList()
            pool.shuffle(random)
            return Result.success(pool.take(count))
        }
        while (picked.size < count) {
            picked.add(random.nextLong(min.toLong(), max.toLong() + 1L).toInt())
        }
        return Result.success(picked.toList())
    }

    fun flipCoin(random: Random = Random.Default): String =
        if (random.nextBoolean()) "正面" else "反面"

    fun pickOption(rawText: String, random: Random = Random.Default): Result<String> {
        val options = rawText
            .split('\n', ',', '，', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (options.isEmpty()) {
            return Result.failure(IllegalArgumentException("请至少输入一个候选项"))
        }
        return Result.success(options[random.nextInt(options.size)])
    }
}
