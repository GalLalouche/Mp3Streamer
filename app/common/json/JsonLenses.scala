package common.json

import alleycats.std.map.alleycatsStdInstancesForMap
import play.api.libs.json._

import monocle.{Iso, Lens, Traversal}
import monocle.function.At

import common.json.RichJson._

object JsonLenses {
  val Obj: At[JsObject, String, JsObject] =
    At[JsObject, String, JsObject](key =>
      Lens[JsObject, JsObject](_ / key)(value => _.append(key -> value.asOpt[JsObject])),
    )
  val ObjMap: Iso[JsObject, Map[String, JsValue]] =
    Iso[JsObject, Map[String, JsValue]](_.map)(JsObject.apply)
  val values: Traversal[JsObject, JsValue] = ObjMap ^|->> Traversal.fromTraverse

  def as[A <: JsValue: Reads]: Iso[JsValue, A] = Iso[JsValue, A](_.as[A])(e => e: JsValue)
}
