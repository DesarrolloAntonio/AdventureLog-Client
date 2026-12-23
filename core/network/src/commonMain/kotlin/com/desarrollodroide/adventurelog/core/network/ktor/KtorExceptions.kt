package com.desarrollodroide.adventurelog.core.network.ktor

class HttpException(val code: Int, override val message: String) : Exception(message)

/** A trip was made shorter and the days that would go have plans on them: 0.14 leaves it as it was. */
class PlannedDaysException : Exception("The days being removed have plans on them")
