import akka.http.scaladsl.model.HttpResponse

import scala.concurrent.Future
import scala.util.Failure
import akka.actor._
import akka.http.scaladsl.Http
import akka.http.scaladsl.model.{HttpRequest, HttpResponse, StatusCodes, Uri}


class Test extends Actor {

  import context.dispatcher

  implicit val system = ActorSystem("")

  val list = Seq("https://www.warmbeach.com/images/frontpage/slideshow/img-01.jpg",
    "https://i.dailymail.co.uk/i/newpix/2018/08/14/17/1B75E780000005DC-6059391-image-a-43_1534262904235.jpg",
    "https://warmmusic.net/wp-content/uploads/2017/05/warm_logo_orange.svg",
    "https://www.thewarm.org/wp-content/uploads/cropped-WARM-logo-2017-no-tag2.jpg",
    "https://www.midandeastantrim.gov.uk/assets/HealthandWellbeing_-_Warmth.jpg",
    "https://accelerator-origin.kkomando.com/wp-content/uploads/2018/10/fall.jpg",
    "http://www.crossfitlando.com/wp-content/uploads/2017/04/warm-002.jpg",
    "https://www.yourdictionary.com/images/definitions/lg/9096.warm.jpg",
    "https://upload.wikimedia.org/wikipedia/commons/d/db/Staying_Warm_-_Flickr_-_Al_Jazeera_English.jpg")

  def lift(futures: Seq[Future[HttpResponse]])= futures.map(_.recover { case t => Failure(t) })


  val imagesResponseF: Seq[Future[HttpResponse]] = list.map(uri => Http().singleRequest(HttpRequest(uri = uri)))


  for{
    result <- imagesResponseF
  } yield {
    println(result)
    result.foreach(println(_))
  }

  def receive: Receive= {
    case _ =>

  }

}


new Test()