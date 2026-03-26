package com.services.auth

import akka.http.scaladsl.model.{StatusCode, StatusCodes}
import com.api.JsonSupport
import com.exceptions.TokenValidationException
import com.models.{MappingBase, _}
import com.utils.HttpUtils
import pdi.jwt.{Jwt, JwtAlgorithm, JwtClaim}

import scala.util.{Failure, Success, Try}
import play.api.libs.json._

object AuthService extends JsonSupport {

  def createToken(user: TokenPayloadMapping, secret: String, exp: Option[Long] = None): String =
    exp.fold(Jwt.encode(user.toJson, secret, JwtAlgorithm.HS256)) { expiry =>
      Jwt.encode(JwtClaim(user.toJson).issuedNow.expiresIn(expiry), secret, JwtAlgorithm.HS256)
    }

  def isValidToken(token: String, secret: String): Boolean =
    Jwt.isValid(token, secret, Seq(JwtAlgorithm.HS256))

  def decodeToken(token: String, secret: String): Try[String] =
    Jwt.decode(token, secret, Seq(JwtAlgorithm.HS256)) match {
      case Success(value) =>
        Json.parse(value).validate[TokenPayloadMapping] match {
          case JsSuccess(_, _) => Success(value)
          case _: JsError      => Failure(new TokenValidationException("Json validation error for TokenPayload."))
        }
      case Failure(_) => Failure(new TokenValidationException("An error decoding the token happened"))
    }

  def deserializeToken(result: (StatusCode, String)): MappingBase =
    result match {
      case (StatusCodes.OK, token) =>
        HttpUtils.get[TokenPayloadMapping](token) match {
          case JsSuccess(value, _) => value.as[TokenPayloadMapping]
          case e: JsError          => MappingError((JsError toJson e).toString())
        }
      case (StatusCodes.Unauthorized, _) =>
        MappingError("This user is not authorized to access this page.")
      case _ =>
        MappingError("An error happened converting the token.")
    }
}
