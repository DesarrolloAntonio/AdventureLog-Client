package com.desarrollodroide.adventurelog.core.model

/**
 * A tag nobody typed.
 *
 * Importers stamp the identifier a record had in whatever system it came from onto the record they
 * create, so that running the import again updates the place rather than duplicating it. They land
 * in the same list as "hiking" and "with the kids", and the server has no notion of a tag that is
 * only for machines - which is why they show up on the web too.
 *
 * A tag carrying a UUID is one of those. No one types a UUID into a tag box.
 */
private val UUID = Regex(
    "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}",
    RegexOption.IGNORE_CASE
)

fun String.isMachineTag(): Boolean = UUID.containsMatchIn(this)

/**
 * The tags worth showing someone.
 *
 * Only what is shown is filtered, the edit forms included: they still keep every tag the record
 * actually has and save them all, so saving a place never quietly deletes data the user could not
 * see. The cost is that a machine tag cannot be removed from the apps, only from the web.
 */
fun List<String>.userTags(): List<String> = filterNot { it.isMachineTag() }
