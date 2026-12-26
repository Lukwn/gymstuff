package dev.appgym.domain

import java.text.Normalizer
import java.util.Locale

private val marks = Regex("\\p{Mn}+")
private val separators = Regex("[^\\p{L}\\p{N}]+")
private val spaces = Regex("\\s+")

/** Minúsculas y sin tildes. Las claves de importación de GymUp se guardan así: cambiarlo las rompería. */
fun fold(text: String): String = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(marks, "")

/** Palabras de lo escrito en un buscador; «pull-up» cuenta como una. */
fun searchWords(query: String): List<String> =
    fold(query).split(spaces).map { it.replace(separators, "") }.filter { it.isNotEmpty() }

/** Texto en el que buscar, preparado una vez para no repetirlo en cada letra escrita. */
class SearchText(vararg texts: String?) {
    private val spaced = texts.map { fold(it.orEmpty()).replace(separators, " ").trim() }
        .filter { it.isNotEmpty() }
        .joinToString("|")

    /** [spaced] sin espacios; el '|' se queda, para no unir un texto con el siguiente. */
    private val joined = spaced.replace(" ", "")

    /** Posición en [joined] donde empieza cada palabra. */
    private val starts: IntArray = buildList {
        var position = 0
        var previous = ' '
        spaced.forEach { char ->
            if (char != ' ') {
                if (char != '|' && (previous == ' ' || previous == '|')) add(position)
                position++
            }
            previous = char
        }
    }.toIntArray()

    /** [word] dentro de una palabra o, desde el principio de una, uniendo las siguientes: «pullup» está en «Pull-Up». */
    operator fun contains(word: String): Boolean = word in spaced || starts.any { joined.startsWith(word, it) }
}

/** Todas las palabras, en cualquier orden; sin palabras coincide todo. */
fun SearchText.matches(words: List<String>): Boolean = words.all { it in this }
