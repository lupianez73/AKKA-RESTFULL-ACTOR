package com.api

import akka.actor.ActorSystem
import akka.http.scaladsl.server.Directives._
import akka.http.scaladsl.server.Route
import com.routes.RestRoutes

class RestApi(implicit val system: ActorSystem) extends RestRoutes with JsonSupport {
  def routes: Route = createFoton ~ swaggerSpec ~ swaggerUi
}
