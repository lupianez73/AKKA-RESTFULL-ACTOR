package com.actors

import com.typesafe.config.{Config, ConfigFactory}
import akka.actor._
import akka.stream.ActorMaterializer
import com.sksamuel.scrimage.Image
import com.sksamuel.scrimage.composite.AverageComposite
import java.io.File
import java.nio.file.Path
import java.util.UUID.randomUUID

import com.actors.supervisors.ImageTaskDistributor.ActionPerformed
import com.actors.supervisors.config.ActorConfig

import scala.concurrent.ExecutionContext
import scala.util.control.NonFatal

class ImageProcessor extends Actor with ActorLogging with ActorConfig {

  implicit val system: ActorSystem = context.system
  implicit val mat: ActorMaterializer = ActorMaterializer()
  import system.dispatcher

  val conf: Config = ConfigFactory.load()
  val uploadPath: String = conf.getString("paths.uploadPath")

  import ImageProcessor._

  val imgHelper = new ImageHelper()

  def receive: Receive = {
    case DownloadImages(imgs) =>
      imgs.foreach(img => imgHelper.resizeImage(img, s"$uploadPath/${randomUUID.toString}.jpg"))

    case ComposeImages(uploadPath, fotonId, tmpFiles) =>
      log.info("Composing {} images into foton {}", tmpFiles.size, fotonId)
      val replyTo = sender()
      try {
        val sorted = tmpFiles.filter(_.exists()).sortBy(_.getName)
        if (sorted.isEmpty) {
          log.warning("No temp files found for foton {}", fotonId)
          replyTo ! ImageProcessorFailed
        } else {
          imgHelper.compose(sorted, sorted.size - 1).output(new File(uploadPath, s"${fotonId}-foton.jpg"))
          sorted.foreach(_.delete())
          log.info("Composed {} images into {}.jpg, temp files removed", sorted.size, fotonId)
          replyTo ! ActionPerformed
        }
      } catch {
        case NonFatal(e) =>
          log.error(e, "Failed to compose foton {}", fotonId)
          tmpFiles.foreach(_.delete())
          replyTo ! ImageProcessorFailed
      }
  }
}

object ImageProcessor {
  def props: Props = Props[ImageProcessor]

  sealed trait ImageProcessorResponse
  case class DownloadImage(img: Array[Byte], name: String, end: Boolean) extends ImageProcessorResponse
  case class DownloadImages(images: Seq[Array[Byte]]) extends ImageProcessorResponse
  case class ComposeImages(uploadPath: String, fotonId: String, tmpFiles: Seq[java.io.File]) extends ImageProcessorResponse
  case class ResizeImage(img: Array[Byte], name: String, end: Boolean) extends ImageProcessorResponse
  case object FotonCreated extends ImageProcessorResponse
  case object ImageProcessorFailed extends ImageProcessorResponse
  case object FotonResponse extends ImageProcessorResponse
}

class ImageHelper(implicit ec: ExecutionContext, mat: ActorMaterializer, system: ActorSystem) {
  def resizeImage(byteArray: Array[Byte], out: String): Path =
    Image(byteArray)
      .cover(1000, 500)
      .output(out).getFileName

  def compose(imgs: Seq[File], num: Int): Image = {
    val alphas = Seq(1, 0.9, 0.8, 0.6, 0.5)
    val alpha: Double = if (imgs.size - 1 - num <= 4) alphas(imgs.size - 1 - num) else 0.4
    if (num == 0) Image.fromFile(imgs(num))
    else compose(imgs, num - 1).composite(new AverageComposite(0.5), Image.fromFile(imgs(num)))
  }
}
