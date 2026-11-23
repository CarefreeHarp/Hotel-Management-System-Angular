// Lado mayor de las fotos del chat: se ven nítidas a pantalla completa en un portátil.
const MAX_SIDE = 1600;
const JPEG_QUALITY = 0.85;
// Límite del servidor (ChatPhoto.MAX_BYTES). Una foto reducida casi nunca se acerca.
export const MAX_PHOTO_BYTES = 2 * 1024 * 1024;

export interface DownscaledPhoto {
  blob: Blob;
  width: number;
  height: number;
}

/**
 * Reduce la foto en el navegador antes de enviarla: menos datos por la red y en la base. Siempre
 * devuelve JPEG, que el servidor acepta, aunque el original sea WebP o una captura PNG.
 * createImageBitmap aplica la orientación de la cámara (EXIF); el JPEG resultante ya sale derecho.
 * La promesa se rechaza si el navegador no puede leer el formato.
 */
export async function downscalePhoto(file: Blob): Promise<DownscaledPhoto> {
  const bitmap = await createImageBitmap(file);
  try {
    const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
    const width = Math.max(1, Math.round(bitmap.width * scale));
    const height = Math.max(1, Math.round(bitmap.height * scale));
    const canvas = document.createElement('canvas');
    canvas.width = width;
    canvas.height = height;
    const context = canvas.getContext('2d');
    if (!context) {
      throw new Error('Canvas is not available.');
    }
    // JPEG no tiene transparencia: el fondo blanco evita que un PNG transparente quede negro.
    context.fillStyle = '#ffffff';
    context.fillRect(0, 0, width, height);
    context.drawImage(bitmap, 0, 0, width, height);
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', JPEG_QUALITY));
    if (!blob) {
      throw new Error('The photo could not be encoded.');
    }
    return { blob, width, height };
  } finally {
    bitmap.close();
  }
}
