package mains.fixer

import java.util.regex.Pattern

import com.google.common.annotations.VisibleForTesting
import com.google.inject.Inject
import org.apache.commons.lang3.StringUtils
import resource._

import scala.io.Source

import common.LanguageString._
import common.rich.RichT._
import common.rich.collections.RichTraversableOnce._
import common.rich.primitives.RichBoolean._
import common.rich.primitives.RichOption.richOption
import common.rich.primitives.RichString._

class StringFixer @Inject() (detectLanguage: DetectLanguage) {
  import StringFixer._

  def asciiNormalize(s: String): String = try {
    if (s.isWhitespaceOrEmpty)
      return s
    val clean = this.withoutSpecialCharacters(s)
    clean.keepAscii
      .mapIf(_.length < clean.length)
      .to(
        asciiNormalize(
          clean.flatMap(a => toAscii.get(a).getOrThrow(s"Can't asciify '$a' (${a.toInt}) in '$s'")),
        ),
      )
  } catch {
    case e: Exception =>
      // TODO reuse this for Hebrew check as well?
      detectLanguage(s) match {
        case Left(exception) =>
          if (ignoreLangDetectionErrors) {
            scribe.warn(s"Failed to detect language for '$s'", exception)
            s
          } else
            throw exception
        case Right(lang) =>
          if (isExemptLanguage(lang)) {
            scribe.trace(s"Could not asciify <$s>")
            s
          } else {
            scribe.trace(s"Language <$lang> is not exempt")
            throw e
          }
      }
  }

  def withoutSpecialCharacters(s: String): String =
    s.replaceAll(SpecialQuotes, "'")
      .replace("…", "...") |> normalizeDashesAndApostrophes |> StringUtils.stripAccents

  protected def ignoreLangDetectionErrors: Boolean = false
  // TODO reuse this for Hebrew check as well?
  protected def isExemptLanguage(lang: String): Boolean =
    // Japanese, Chinese, and Korean. Life is too short to start asciing those.
    lang == "JAPANESE" || lang == "CHINESE" || lang == "KOREAN"

  def apply(s: String): String = {
    val trimmed = s.replaceAll(AllSpaces, " ").trim
    if (trimmed.isEmpty)
      return trimmed
    if (trimmed.hasHebrew)
      trimmed
        .replaceAll(
          SpecialQuotes,
          "\"",
        ) |> normalizeDashesAndApostrophes // Keep '"' for Hebrew acronyms.
    else {
      val words = trimmed.splitWithDelimiters(Delimiters)
      // The first word is always capitalized (e.g., The Who), while the other words will only be
      // force-capitalized if they appear after a separator, e.g., The Whole (The Song of the Band).
      fixWord(words.head, forceCapitalization = true) + words.pairSliding
        .map { case (wordBefore, word) =>
          fixWord(word, forceCapitalization = wordBefore.trim.matches(Delimiters))
        }
        .mkString("")
        .replaceAll(ConjunctiveN, " n'")
        .replaceAll(Vs, " vs. ")
    }
  }

  private def fixWord(unnormalizedWord: String, forceCapitalization: Boolean): String = {
    val word = asciiNormalize(unnormalizedWord)
    lazy val lowerCase = word.toLowerCase
    if (forceCapitalization.isFalse && lowerCaseSet(lowerCase)) lowerCase
    else if (word.matches(RomanPattern) || word.matches(RomanDoublePattern)) word.toUpperCase
    else if (word.matches(MixedCapsPattern)) word // mixed caps
    else if (word.head.isDigit && word.exists(_.isDigit.isFalse)) lowerCase // 1st, 2nd, etc.
    else if (word.equalsIgnoreCase("i")) word.toUpperCase
    else if (word.matches(DottedAcronymPattern)) word.toUpperCase // A.B.C. pattern
    else pascalCaseWord(word)
  }
}

object StringFixer {
  @VisibleForTesting
  private[fixer] val lowerCaseWords = Vector(
    "'em",
    "a",
    "ain't",
    "all",
    "am",
    "an",
    "and",
    "are",
    "aren't",
    "as",
    "at",
    "be",
    "but",
    "by",
    "can",
    "can't",
    "cannot",
    "da",
    "de",
    "di",
    "did",
    "didn't",
    "do",
    "doesn't",
    "don't",
    "for",
    "from",
    "get",
    "got",
    "gotten",
    "had",
    "has",
    "have",
    "her",
    "his",
    "il",
    "in",
    "into",
    "is",
    "isn't",
    "it",
    "it's",
    "its",
    "la",
    "le",
    "lo",
    "may",
    "me",
    "mine",
    "my",
    "not",
    "of",
    "on",
    "or",
    "our",
    "ours",
    "ov",
    "shall",
    "should",
    "so",
    "su",
    "than",
    "that",
    "the",
    "their",
    "theirs",
    "them",
    "then",
    "there",
    "these",
    "thine",
    "this",
    "those",
    "through",
    "thy",
    "to",
    "too",
    "up",
    "upon",
    "van",
    "von",
    "was",
    "wasn't",
    "were",
    "weren't",
    "will",
    "with",
    "without",
    "won't",
    "would",
    "wouldn't",
    "your",
  )
  private val lowerCaseSet = lowerCaseWords.toSet

  private def pascalCaseWord(w: String): String = w.toLowerCase.capitalize

  // At least 3 to avoid uppercasing Italian propositions like "di" or "mi"
  private val RomanPattern = Pattern.compile("[IVXMLivxml]{3,}")
  private val RomanDoublePattern = Pattern.compile("([IVXML])\\1", Pattern.CASE_INSENSITIVE)
  private val MixedCapsPattern = Pattern.compile(".*[A-Z].*")
  private val DottedAcronymPattern = Pattern.compile("(\\w\\.)+")
  private val ConjunctiveN = Pattern.compile(" '?[Nn]'")
  private val Vs = Pattern.compile(""" vs\.? """, Pattern.CASE_INSENSITIVE)
  // \p{Z}: any kind of whitespace or invisible separator.
  private val AllSpaces = Pattern.compile("""\p{Z}""")
  val SpecialQuotes: Pattern = Pattern.compile("[“”]")
  val SpecialApostrophes: Pattern = Pattern.compile("[‘’�´]")
  private val SpecialDashes = Pattern.compile("[—–-−‐]")

  private val Delimiters = Pattern.compile("""[ ()\-:/"&.]+""")

  // Modified from https://stackoverflow.com/a/29364083/736508
  // TODO RichFile should really start using UTF-8 by default
  private val toAscii: Map[Char, String] =
    managed(Source.fromInputStream(getClass.getResourceAsStream("ascii.txt"), "UTF-8"))
      .map(_.getLines().map(_.splitParse(":", _.toSeq.single, identity)).toMap)
      .tried
      .get
      .++(33.to(126).map(_.toChar :-> (_.toString)))
  private def normalizeDashesAndApostrophes(s: String) =
    s.replaceAll(SpecialApostrophes, "'").replaceAll(SpecialDashes, "-")
}
