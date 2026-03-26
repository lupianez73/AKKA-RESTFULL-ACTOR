package com

import akka.actor.ActorSystem
import akka.stream.ActorMaterializer
import akka.util.Timeout
import akka.http.scaladsl.Http
import akka.event.{Logging, LoggingAdapter}
import com.api.RestApi

import scala.concurrent.duration._
import com.typesafe.config.ConfigFactory

import scala.util.{Failure, Success}

object MainService extends App {
  implicit val system: ActorSystem = ActorSystem("fotonesSystem")
  implicit val timeout: Timeout = Timeout(20 seconds)
  implicit val materializer: ActorMaterializer = ActorMaterializer()
  implicit val executionContext = system.dispatcher
  implicit val log: LoggingAdapter = Logging(system, MainService.getClass)

  val config = ConfigFactory.load()
  val host = config.getString("service.host")
  val port = config.getInt("service.port")

  val routes = new RestApi().routes

  Http(system).bindAndHandle(routes, host, port).onComplete {
    case Success(_)         => println(s"Server listening on port http://$host:$port")
    case Failure(exception) => log.error("error message: " + exception.getMessage)
  }
}
