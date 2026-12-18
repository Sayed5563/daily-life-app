package app.dailylife.core.grow

data class SkillStep(val id: String, val title: String, val done: Boolean = false)

data class Skill(val id: String, val name: String, val steps: List<SkillStep>) {
    fun nextStep(): SkillStep? = steps.firstOrNull { !it.done }

    /** (steps done, total steps). */
    fun progress(): Pair<Int, Int> = steps.count { it.done } to steps.size

    /** Marks the step done; an unknown id leaves the skill unchanged. */
    fun complete(stepId: String): Skill =
        copy(steps = steps.map { if (it.id == stepId) it.copy(done = true) else it })
}
