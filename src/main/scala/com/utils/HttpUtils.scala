package com.utils

import java.net.URLEncoder

import com.models.ModelsBase
import com.typesafe.config.ConfigFactory
import play.api.libs.json._
import com.typesafe.scalalogging.LazyLogging 


object HttpUtils extends  LazyLogging {
  private val config = ConfigFactory.load()

  def getQueryString(entity: ModelsBase): String = {
    val keyValue = entity.getClass.getDeclaredFields.toList zip entity.productIterator.toList
    val queryPair = for { (key, value) <- keyValue } yield (key.getName, value)
    queryPair.flatMap {
      case (key, Some(value)) => Some("%s=%s".format(key, URLEncoder.encode(s"$value")))
      case (_, None)          => None
      case (key, value)       => Some("%s=%s".format(key, URLEncoder.encode(s"$value")))
    }.mkString("&", "&", "")
  }

  def getCustomSearchUrl(dm: ModelsBase): String = {
    val urlConfig = List(config.getString("googleSearch.key"), config.getString("googleSearch.cx")).mkString("&", "&", "")
    val url = config.getString("googleSearch.base") + urlConfig + getQueryString(dm)
    logger.info(s"Google Search URL: $url")
    url
  }

  def errorMsg(msg: String): JsObject =
    Json.obj("status" -> "error", "message" -> msg)

  def get[A](a: String)(implicit reads: Reads[A], writes: Writes[A]): JsResult[JsValue] =
    Json.parse(a).validate[A] match {
      case JsSuccess(jsn, _) => JsSuccess(Json.toJson(jsn))
      case _: JsError        => JsError("An error happened validating json")
    }
}
