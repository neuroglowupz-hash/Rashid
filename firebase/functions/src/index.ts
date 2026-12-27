import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { logger } from "firebase-functions";
import { initializeApp } from "firebase-admin/app";
import { FieldValue, getFirestore } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";

initializeApp();

const GLOBAL_TOPIC = "global_live_wallpapers";
const AUTO_HIDE_REPORT_THRESHOLD = 5;

/**
 * Broadcasts a data-only FCM message whenever a new wallpaper metadata document is created.
 * Data-only messages ensure WallpaperMessagingService.onMessageReceived() executes even when
 * the app is backgrounded or killed, allowing WorkManager to fetch and hot-swap silently.
 */
export const onWallpaperCreated = onDocumentCreated(
  "wallpapers/{wallpaperId}",
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const data = snap.data();
    const wallpaperId = event.params.wallpaperId;
    const videoUrl = String(data.videoUrl ?? "");
    const caption = String(data.caption ?? "").slice(0, 120);
    const fileName = String(data.fileName ?? `${wallpaperId}.mp4`);

    if (!videoUrl.startsWith("https://")) {
      logger.warn("Skipping FCM broadcast for invalid videoUrl", { wallpaperId });
      return;
    }

    const messageId = await getMessaging().send({
      topic: GLOBAL_TOPIC,
      data: {
        wallpaperId,
        videoUrl,
        caption,
        fileName,
      },
      android: {
        priority: "high",
        ttl: 3600 * 1000, // 1 hour
      },
    });

    logger.info("Broadcast new live wallpaper to topic", {
      topic: GLOBAL_TOPIC,
      wallpaperId,
      messageId,
    });
  }
);

/**
 * Aggregates moderation reports and automatically hides heavily reported wallpapers.
 */
export const onWallpaperReported = onDocumentCreated(
  "reports/{reportId}",
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const wallpaperId = String(snap.data().wallpaperId ?? "");
    if (!wallpaperId) return;

    const db = getFirestore();
    const wallpaperRef = db.collection("wallpapers").doc(wallpaperId);

    await db.runTransaction(async (tx) => {
      const doc = await tx.get(wallpaperRef);
      if (!doc.exists) return;

      const currentCount = Number(doc.data()?.reportCount ?? 0);
      const nextCount = currentCount + 1;
      const updates: Record<string, unknown> = {
        reportCount: FieldValue.increment(1),
      };

      if (nextCount >= AUTO_HIDE_REPORT_THRESHOLD) {
        updates.status = "removed";
        logger.warn("Auto-hiding wallpaper after report threshold", {
          wallpaperId,
          reportCount: nextCount,
        });
      }

      tx.update(wallpaperRef, updates);
    });
  }
);
