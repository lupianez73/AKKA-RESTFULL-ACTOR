package com.services

import akka.actor.ActorSystem
import akka.http.scaladsl.model._
import akka.stream.ActorMaterializer
import akka.http.scaladsl.{Http, HttpExt}
import akka.event.Logging
import akka.http.scaladsl.marshalling.ToResponseMarshallable
import spray.json.JsValue

import scala.concurrent.duration._
import scala.concurrent.{ExecutionContext, Future}

object HttpClient {
  def apply()(implicit system: ActorSystem, materializer: ActorMaterializer, cx: ExecutionContext) = new HttpClientBase()
}

class HttpClientBase()(implicit materializer: ActorMaterializer, cx: ExecutionContext, system: ActorSystem) extends HttpClientMaster {

  val http: HttpExt = Http()

  final case class get(uri: String) {
    def getFuture: Future[HttpResponse] = http.singleRequest(request(uri))
    def getResult: ToResponseMarshallable = HttpClientBase.this.getResult(uri, getFuture)
  }

  final case class post(uri: String, payload: JsValue) {
    def getFuture: Future[HttpResponse] = http.singleRequest(request(uri, HttpMethods.POST,
      entity = Some(HttpEntity(ContentTypes.`application/json`, payload.toString.getBytes))))
    def getResult: ToResponseMarshallable = HttpClientBase.this.getResult(uri, getFuture)
  }

  def put: Future[HttpResponse] = ???

  def delete: Future[HttpResponse] = ???
}

trait HttpClientMaster extends ResponseConverters {

  def request(uri: String, method: HttpMethod = HttpMethods.GET, protocol: HttpProtocol = HttpProtocols.`HTTP/1.1`,
              entity: Option[RequestEntity] = None): HttpRequest =
    entity.fold(HttpRequest(uri = uri, method = method, protocol = protocol)) { e =>
      HttpRequest(uri = uri, method = method, protocol = protocol, entity = e)
    }

  def getResult(uri: String, f: Future[HttpResponse])(implicit system: ActorSystem, materializer: ActorMaterializer, cx: ExecutionContext): Future[(Int, String)] = {
    val log = Logging(system, this.getClass)
    f.flatMap { response =>
      response.entity.toStrict(2.seconds).map(c => (response, c.data.utf8String)).map {
        case (resp, content) if resp.status == StatusCodes.OK || resp.status == StatusCodes.Created =>
          (StatusCodes.OK.intValue, content)
        case (resp, _) =>
          log.error(response.httpMessage.toString)
          log.error(s"error found in class: ${this.getClass}")
          (resp.status.intValue, "Something was wrong with your request. Contact Support")
      }
    }
  }
}

trait ResponseConverters {

  case class GetJson(responseF: Future[HttpResponse])(implicit system: ActorSystem, materializer: ActorMaterializer, cx: ExecutionContext) {
    val res: Future[Future[String]] = for {
      response <- responseF
    } yield {
      response.entity.toStrict(2.seconds).map(c => (response, c.data.utf8String)).map {
        case (resp, content) if resp.status == StatusCodes.OK || resp.status == StatusCodes.Created => content
        case (_, _) => "Something went wrong with this request. Please contact support."
      }
    }
  }

  class GetResponseToMarshaller(f: Future[HttpResponse])(implicit system: ActorSystem, materializer: ActorMaterializer, cx: ExecutionContext) {
    val log = Logging(system, this.getClass)

    private def toBeFlatted(response: HttpResponse): Future[(Int, String)] = {
      response.entity.toStrict(2.seconds).map(c => (response, c.data.utf8String)).map {
        case (resp, content) if resp.status == StatusCodes.OK || resp.status == StatusCodes.Created =>
          (StatusCodes.OK.intValue, content)
        case (resp, _) =>
          log.error(response.httpMessage.toString)
          log.error(s"error found in class: ${this.getClass}")
          (resp.status.intValue, "Something was wrong with your request. Contact Support")
      }
    }

    val result: Future[(Int, String)] = f.flatMap(toBeFlatted)
  }
}
