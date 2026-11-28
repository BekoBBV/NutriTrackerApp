import * as ImagePicker from 'expo-image-picker';
import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';

// Longest side after shrinking. A label stays readable for the vision model at this size,
// while the upload drops from 3-5 MB (iPhone photo) to roughly 300-500 KB: faster on mobile data
// and far below the backend's 5 MB limit.
export const MAX_SIDE = 1600;
export const JPEG_QUALITY = 0.75;

export class PhotoPermissionError extends Error {}

/**
 * Lets the user take or choose a photo and returns a small JPEG ready for upload,
 * or null if they cancelled.
 * @param {'camera'|'library'} source
 */
export async function pickPhoto(source) {
  const permission =
    source === 'camera'
      ? await ImagePicker.requestCameraPermissionsAsync()
      : await ImagePicker.requestMediaLibraryPermissionsAsync();
  if (!permission.granted) {
    throw new PhotoPermissionError(
      source === 'camera'
        ? 'NutriScan needs the camera to photograph food. Allow it in the iPhone Settings app.'
        : 'NutriScan needs your photos to read a food photo. Allow it in the iPhone Settings app.',
    );
  }

  const options = { mediaTypes: ['images'], quality: 1, allowsEditing: false };
  const result =
    source === 'camera'
      ? await ImagePicker.launchCameraAsync(options)
      : await ImagePicker.launchImageLibraryAsync(options);
  if (result.canceled || !result.assets?.length) return null;

  return shrinkToJpeg(result.assets[0]);
}

/**
 * Always re-encodes as JPEG, even if the photo is already small: photos from the iPhone library are
 * often HEIC, which the backend does not accept (it checks the real file bytes: JPEG, PNG or WebP).
 */
async function shrinkToJpeg(asset) {
  const context = ImageManipulator.manipulate(asset.uri);
  const longest = Math.max(asset.width ?? 0, asset.height ?? 0);
  if (longest > MAX_SIDE) {
    // Resizing one side keeps the aspect ratio; pick the longer one so portrait photos shrink too.
    context.resize(asset.width >= asset.height ? { width: MAX_SIDE } : { height: MAX_SIDE });
  }
  const image = await context.renderAsync();
  try {
    const saved = await image.saveAsync({ compress: JPEG_QUALITY, format: SaveFormat.JPEG });
    return { uri: saved.uri, width: saved.width, height: saved.height, mimeType: 'image/jpeg' };
  } finally {
    // Native image memory is not freed by the JS garbage collector on its own.
    image.release();
    context.release();
  }
}
