package common.io

import java.net.HttpURLConnection

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import play.api.libs.json.{JsArray, JsObject, Json}

import scala.concurrent.{ExecutionContext, Future}

import common.rich.func.kats.ToMoreMonadErrorOps.toMoreMonadErrorThrowableOps

import common.io.WSAliases._
import common.rich.RichT.richT

object RichWSResponse {
  implicit class richWSResponse($ : WSResponse) {
    def bytes: Array[Byte] = $.bodyAsBytes.toArray
    def document(decodeUtf: Boolean): Document =
      Jsoup.parse(string.mapIf(decodeUtf).to(UtfDecoder(_)))
    def string: String = new String(bytes, "UTF-8")
    def jsonObject: JsObject = Json.parse(string).as[JsObject]
    def jsonArray: JsArray = Json.parse(string).as[JsArray]
    def document: Document = Jsoup.parse(string)
  }

  implicit class richWSResponseFuture(private val $ : Future[WSResponse])(implicit
      ec: ExecutionContext,
  ) {
    def filterOk: Future[WSResponse] = $.filterWithMessageF(
      _.status == HttpURLConnection.HTTP_OK,
      e => s"Got status code <${e.status}> from ${e.uri}\nMessage body\n: ${e.body}",
    )
  }
}
