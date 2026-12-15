package backend.external.expansions

import io.lemonlabs.uri.Url
import org.scalatest.OptionValues.convertOptionToValuable
import org.scalatest.freespec.AnyFreeSpec
import play.api.libs.json.{JsObject, Json}

import monocle.Monocle.toApplyLensOps
import monocle.function.At

import common.json.JsonLenses
import common.rich.RichFile.richFile
import common.rich.RichT.richT
import common.test.AuxSpecs

class WikidataEnglishOrHebrewExtenderFactoryTest extends AnyFreeSpec with AuxSpecs {
  private val json = getResourceFile("wikiapi.json").readAll |> (e => Json.parse(e).as[JsObject])

  "Basic parsing" in {
    WikidataEnglishOrHebrewExtenderFactory.parse(json).value shouldReturn Url.parse(
      "https://en.wikipedia.org/wiki/Douglas_Adams",
    )
  }
  "No English defaults to Hebrew" in {
    val withoutEnglish = modifyLinks(removeLang("enwiki"))
    WikidataEnglishOrHebrewExtenderFactory.parse(withoutEnglish).value shouldReturn Url.parse(
      "https://he.wikipedia.org/wiki/%D7%93%D7%90%D7%92%D7%9C%D7%A1_%D7%90%D7%93%D7%9E%D7%A1",
    )
  }
  "No English or Hebrew returns None" in {
    val withoutEither = modifyLinks(removeLang("enwiki") andThen removeLang("hewiki"))
    WikidataEnglishOrHebrewExtenderFactory.parse(withoutEither) shouldBe empty
  }

  private def modifyLinks(f: JsObject => JsObject): JsObject =
    json
      .&|->(JsonLenses.Obj.at("entities"))
      .^|->>(JsonLenses.values)
      .^<->(JsonLenses.as[JsObject])
      .^|->(JsonLenses.Obj.at("sitelinks"))
      .modify(f)
  private def removeLang(lang: String): JsObject => JsObject =
    At.remove(lang)(_)(At.fromIso(JsonLenses.ObjMap)(At.atMap))
}
