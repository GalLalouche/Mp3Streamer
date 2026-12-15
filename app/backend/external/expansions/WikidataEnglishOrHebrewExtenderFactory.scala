package backend.external.expansions

import backend.FutureOption
import backend.external.{BaseLink, BaseLinks, Host}
import backend.recon.Reconcilable
import com.google.common.annotations.VisibleForTesting
import com.google.inject.Inject
import io.lemonlabs.uri.Url
import play.api.libs.json.JsObject

import scala.concurrent.{ExecutionContext, Future}

import cats.data.OptionT

import common.io.InternetTalker
import common.io.RichWSResponse._
import common.json.RichJson.DynamicJson
import common.rich.RichT.richT
import common.rich.collections.RichTraversableOnce.richTraversableOnce

private class WikidataEnglishOrHebrewExtenderFactory @Inject() (
    it: InternetTalker,
    ec: ExecutionContext,
) {
  private implicit val iec: ExecutionContext = ec
  def create[R <: Reconcilable]: ExternalLinkExpander[R] = new ExternalLinkExpander[R] {
    override def sourceHost: Host = Host.Wikidata
    override def potentialHostsExtracted: Iterable[Host] = Vector(Host.Wikipedia)
    override def expand: BaseLink[R] => Future[BaseLinks[R]] =
      l =>
        go(wikidataId = l.link.path.parts.last)
          .map(BaseLink[R](_, Host.Wikipedia))
          .value
          .map(_.toVector)
  }

  private def go(wikidataId: String): FutureOption[Url] =
    it.get(url(wikidataId))
      .filterOk
      .map(_.jsonObject |> WikidataEnglishOrHebrewExtenderFactory.parse)
      .|>(OptionT.apply)

  private def url(wikidataId: String): Url =
    Url
      .parse("https://www.wikidata.org/w/api.php")
      .addParams(
        "action" -> "wbgetentities",
        "ids" -> wikidataId,
        "props" -> "sitelinks/urls",
        "sitefilter" -> "enwiki|hewiki",
        "format" -> "json",
      )
}

private object WikidataEnglishOrHebrewExtenderFactory {
  @VisibleForTesting
  def parse(json: JsObject): Option[Url] = {
    val siteLinks = json./("entities").value.values.single./("sitelinks").value
    def getLang(lang: String): Option[String] =
      siteLinks.get(lang + "wiki").map(_.str("url"))
    getLang("en").orElse(getLang("he")).map(Url.parse)
  }
}
