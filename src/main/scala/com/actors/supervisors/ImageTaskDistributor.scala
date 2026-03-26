package com.actors.supervisors

import java.awt.image.BufferedImage
import java.io.File
import java.util.UUID.randomUUID

import com.actors.ImageProcessor._
import com.actors.ImageProcessor
import com.actors.supervisors.ImageTaskDistributor.ProcessImages
import akka.actor._
import akka.http.scaladsl.Http
import akka.http.scaladsl.model.{HttpRequest, HttpResponse, StatusCode, StatusCodes}
import akka.stream.ActorMaterializer
import akka.util.ByteString
import com.actors.supervisors.config.ActorConfig
import com.actors.supervisors.strategy.CrashRequest
import com.sksamuel.scrimage.Image
import com.typesafe.config.{Config, ConfigFactory}
import play.api.libs.json.JsValue
import com.api.CBreaker

import scala.concurrent.Future
import scala.util.control.NonFatal

class ImageTaskDistributor extends CBreaker with ActorConfig {
  import context.dispatcher

  implicit val system: ActorSystem = context.system
  implicit val mat: ActorMaterializer = ActorMaterializer()

  val conf: Config = ConfigFactory.load()
  val uploadPath: String = conf.getString("paths.uploadPath")

  private def createImageProcessor(id: String): ActorRef =
    context.actorOf(ImageProcessor.props, s"image-processor-$id")

  private def downloadImage(uri: String): Future[Option[ByteString]] =
    Http().singleRequest(HttpRequest(uri = uri)).flatMap {
      case HttpResponse(StatusCodes.OK, _, entity, _) =>
        entity.dataBytes.runFold(ByteString(""))(_ ++ _).map(Some(_))
      case HttpResponse(code, _, entity, _) =>
        entity.discardBytes()
        log.warning("Failed to download image from [{}], status: {}", uri, code)
        Future.successful(None)
    }.recover {
      case NonFatal(e) =>
        log.warning("Error downloading image from [{}]: {}", uri, e.getMessage)
        None
    }

  private def clearTempFiles(): Unit = {
    val base = new File(uploadPath)
    Option(base.listFiles()).getOrElse(Array.empty)
      .filter(f => f.isFile && f.getName.startsWith("tmp_"))
      .foreach(_.delete())
  }

  def receive: Receive = {
    case ProcessImages(images) =>
      clearTempFiles()
      val fotonId = randomUUID.toString
      val urls = images.flatMap(_.asOpt[String])
      val imageProcessor = createImageProcessor(fotonId)
      Future.sequence(urls.map(downloadImage)).foreach { results =>
        val tmpFiles = results.flatten.flatMap { byteString =>
          try {
            val tmp = new File(uploadPath, s"tmp_${randomUUID.toString}.jpg")
            Image(byteString.toArray).output(tmp.getPath)
            Some(tmp)
          } catch {
            case NonFatal(e) =>
              log.warning("Failed to save image: {}", e.getMessage)
              None
          }
        }
        log.info("Saved {} of {} images, triggering composition for foton {}", tmpFiles.size, urls.size, fotonId)
        if (tmpFiles.nonEmpty) imageProcessor ! ComposeImages(uploadPath, fotonId, tmpFiles)
        else log.warning("No images saved for foton {}", fotonId)
      }

    case CrashRequest(ref, how) => ref ! CrashRequest(ref, how)
    case msg                    => log.warning("Unhandled message: {}", msg)
  }
}

object ImageTaskDistributor {
  sealed trait ImageTaskDistributorResponse

  case class ImageCreated(image: File) extends ImageTaskDistributorResponse
  case class GetImagesList(images: Seq[String]) extends ImageTaskDistributorResponse
  case class CropImage(buffImg: BufferedImage) extends ImageTaskDistributorResponse
  case class ProcessImages(images: Seq[JsValue]) extends ImageTaskDistributorResponse

  case object ActionPerformed extends ImageTaskDistributorResponse
  case object Response extends ImageTaskDistributorResponse

  def props: Props = Props[ImageTaskDistributor]
}
