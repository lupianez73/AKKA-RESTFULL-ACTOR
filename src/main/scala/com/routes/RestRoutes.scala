package com.routes

import java.util.concurrent.TimeUnit

import akka.actor.{ActorRef, ActorSystem}
import akka.http.scaladsl.model._
import akka.http.scaladsl.model.headers.{Authorization, OAuth2BearerToken}
import akka.http.scaladsl.server.Directives._
import akka.http.scaladsl.server.{Directive1, Route}
import akka.http.scaladsl.unmarshalling.Unmarshal
import akka.stream.ActorMaterializer
import akka.util.Timeout
import com.api.JsonSupport
import com.actors.supervisors.ImageTaskDistributor
import com.actors.supervisors.ImageTaskDistributor.ProcessImages
import com.models.EntityModels._
import com.models.{MappingError, TokenPayloadMapping}
import com.services.{HttpClient, HttpClientBase}
import com.services.auth.AuthService.{decodeToken, deserializeToken, isValidToken}
import com.typesafe.config.ConfigFactory
import com.typesafe.scalalogging.Logger
import com.utils.HttpUtils
import play.api.libs.json.{JsValue, Json}

import scala.concurrent.duration._
import scala.concurrent.{ExecutionContext, Future}
import scala.util._
import scala.io.Source

trait RestRoutes extends imageDistributorApi with JsonSupport {
  implicit val system: ActorSystem

  private val conf = ConfigFactory.load()
  private val askTimeoutDuration = conf.getDuration("akka.ask-timeout-duration", TimeUnit.SECONDS)

  implicit val materializer: ActorMaterializer = ActorMaterializer()
  implicit val timeout: Timeout = Timeout(askTimeoutDuration, TimeUnit.SECONDS)
  implicit val executionContext: ExecutionContext = system.dispatcher
  implicit def httpClient: HttpClientBase = HttpClient()

  val apiVersion: String = conf.getString("api.version")
  val log: Logger = Logger(this.getClass)

  def setPath(path: String): String = apiVersion + path

  private def extractBearerToken(authHeader: Option[Authorization]): Option[String] =
    authHeader.collect {
      case Authorization(OAuth2BearerToken(token)) => token
    }

  def swaggerSpec: Route =
    path("api-docs") {
      get {
        val yaml = Source.fromResource("swagger.yaml").mkString
        complete(HttpEntity(ContentTypes.`text/plain(UTF-8)`, yaml))
      }
    }

  def swaggerUi: Route =
    path("swagger") {
      get {
        val html = Source.fromResource("swagger-ui.html").mkString
        complete(HttpEntity(ContentTypes.`text/html(UTF-8)`, html))
      }
    }

  def createFoton: Route = {
    val secret = conf.getString("app.auth.secretKey")
    val imageDistributor: ActorRef = system.actorOf(ImageTaskDistributor.props)

    def authenticated: Directive1[(StatusCode, String)] =
      optionalHeaderValueByType(classOf[Authorization]).map(extractBearerToken).flatMap {
        case Some(token) if isValidToken(token, secret) =>
          decodeToken(token, secret) match {
            case Success(value) => provide(StatusCodes.OK -> value)
            case Failure(e) =>
              log.debug(e.toString)
              provide(StatusCodes.Unauthorized -> "Token is not Valid.")
          }
        case Some(token) if !isValidToken(token, secret) =>
          provide(StatusCodes.Unauthorized -> "Token has expired or is no longer valid.")
      }

    path("v1" / "upload") {
      get {
        complete(HttpEntity(ContentTypes.`text/html(UTF-8)`, ""))
      } ~
      post {
        // authenticated { result =>
          // deserializeToken(result) match {
          //   case MappingError(msg) =>
          //     complete(HttpResponse(StatusCodes.Unauthorized,
          //       entity = HttpEntity(ContentTypes.`application/json`, HttpUtils.errorMsg(msg).toString)))
          //   case t: TokenPayloadMapping =>
              entity(as[Foton]) { ft =>
                val mockEnabled = conf.getBoolean("mock.enabled")
                val searchResultF: Future[Seq[play.api.libs.json.JsValue]] =
                  if (mockEnabled) {
                    log.info("Mock enabled — loading response from customsearch.json")
                    val body = Source.fromResource("customsearch.json").mkString
                    Future.successful(Json.parse(body) \ "items" \\ "link")
                  } else {
                    httpClient.get(HttpUtils.getCustomSearchUrl(ft)).getFuture.flatMap { response =>
                      Unmarshal(response.entity).to[String].map { body =>
                        Json.parse(body) \ "items" \\ "link"
                      }
                    }
                  }

                searchResultF.foreach(images => imageDistributor ! ProcessImages(images))

                complete("images are being processed")
              }
          // }
        // }
      }
    }
  }
}

trait imageDistributorApi
