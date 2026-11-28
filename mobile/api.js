// Every backend call lives here (PLAN: screens never call fetch themselves).
// Adds the X-App-Key header, a time limit per call, and turns failures into readable ApiErrors.
import { ApiError, configError, errorFromResponse, offlineError, timeoutError } from './lib/errors';

// Inlined at bundle time: from mobile/.env with `npx expo start`, from EAS environment variables
// with `eas update`. The app key is NOT a secret once it is in the app (PLAN: basic protection only).
const BASE_URL = process.env.EXPO_PUBLIC_API_URL;
const APP_KEY = process.env.EXPO_PUBLIC_APP_KEY;

/**
 * Time limits in ms. The server sleeps after 15 min (cold start measured: 58 s), and a meal scan
 * can take ~2.5 min in the worst case (Cloudflare 30 s timeouts + retries + USDA), so the AI calls
 * get long limits. Plain reads stay short so a dead connection is reported quickly.
 */
export const TIMEOUTS = {
  health: 75_000,
  read: 75_000, // also covers a cold start when the app opens on Today
  write: 30_000,
  calculate: 60_000,
  labelScan: 90_000,
  mealScan: 180_000,
  describe: 120_000, // text model 2-3 times + USDA, no photo upload
};

export const serverUrl = BASE_URL;

async function request(path, { method = 'GET', body, timeout = TIMEOUTS.read } = {}) {
  if (!BASE_URL || !APP_KEY) throw configError();

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeout);
  let response;
  try {
    response = await fetch(BASE_URL + path, {
      method,
      headers: {
        'X-App-Key': APP_KEY,
        Accept: 'application/json',
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });
  } catch (e) {
    throw controller.signal.aborted ? timeoutError() : offlineError();
  } finally {
    clearTimeout(timer);
  }

  if (response.status === 204) return null;
  const data = await readJson(response);
  if (!response.ok) throw errorFromResponse(response.status, data, response.headers.get('Retry-After'));
  return data;
}

async function readJson(response) {
  try {
    return await response.json();
  } catch {
    return null; // e.g. an HTML error page from the host's proxy
  }
}

/**
 * Photo upload as multipart/form-data with XMLHttpRequest instead of fetch:
 * on SDK 58 the global fetch is Expo's own, and its FormData does not support React Native's
 * `{ uri, name, type }` file parts (checked in expo/src/winter/fetch/convertFormData.ts).
 * XMLHttpRequest is React Native's built-in networking and streams the file from disk itself.
 * It also reports upload progress, which the scan screens show.
 */
function upload(path, photo, { timeout, onProgress } = {}) {
  if (!BASE_URL || !APP_KEY) return Promise.reject(configError());

  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', BASE_URL + path);
    xhr.setRequestHeader('X-App-Key', APP_KEY);
    xhr.setRequestHeader('Accept', 'application/json');
    xhr.timeout = timeout;
    if (onProgress && xhr.upload) {
      xhr.upload.onprogress = (e) => {
        if (e.lengthComputable && e.total > 0) onProgress(e.loaded / e.total);
      };
    }
    xhr.onload = () => {
      let data = null;
      try {
        data = JSON.parse(xhr.responseText);
      } catch {
        // keep null
      }
      if (xhr.status >= 200 && xhr.status < 300) resolve(data);
      else reject(errorFromResponse(xhr.status, data, xhr.getResponseHeader('Retry-After')));
    };
    xhr.ontimeout = () => reject(timeoutError());
    xhr.onerror = () => reject(offlineError());

    const form = new FormData();
    // Field name "image" is what ScanController expects.
    form.append('image', { uri: photo.uri, name: 'photo.jpg', type: photo.mimeType ?? 'image/jpeg' });
    xhr.send(form);
  });
}

// ---- Endpoints (shapes: see the backend DTOs) ----

/** GET /api/health: no key needed, touches no database. Used to wake the server. */
export async function health() {
  if (!BASE_URL) throw configError();
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUTS.health);
  try {
    const response = await fetch(`${BASE_URL}/api/health`, { signal: controller.signal });
    if (!response.ok) throw errorFromResponse(response.status, await readJson(response), null);
    return await response.json();
  } catch (e) {
    if (e instanceof ApiError) throw e;
    throw controller.signal.aborted ? timeoutError() : offlineError();
  } finally {
    clearTimeout(timer);
  }
}

/** Today (or `date` as "YYYY-MM-DD"): totals, meals with entries, verified %. */
export function getDay(date) {
  return request(date ? `/api/log?date=${encodeURIComponent(date)}` : '/api/log');
}

export function getWeek() {
  return request('/api/log/week');
}

/** One food entry. `per100` values are scaled to `amount` by the backend. */
export function logEntry(entry) {
  return request('/api/log', { method: 'POST', body: entry, timeout: TIMEOUTS.write });
}

export function deleteEntry(id) {
  return request(`/api/log/${encodeURIComponent(id)}`, { method: 'DELETE', timeout: TIMEOUTS.write });
}

/** Today's water: { date, totalMl, goalMl, entries: [{ id, amountMl, loggedAt }] }. */
export function getWater() {
  return request('/api/water');
}

export function addWater(amountMl) {
  return request('/api/water', { method: 'POST', body: { amountMl }, timeout: TIMEOUTS.write });
}

export function deleteWater(id) {
  return request(`/api/water/${encodeURIComponent(id)}`, { method: 'DELETE', timeout: TIMEOUTS.write });
}

export function getProfile() {
  return request('/api/profile');
}

/** Kcal goal plus, optionally, the water goal in ml (left out = unchanged). */
export function updateProfile(dailyKcalGoal, dailyWaterGoalMl) {
  return request('/api/profile', { method: 'PUT', body: { dailyKcalGoal, dailyWaterGoalMl }, timeout: TIMEOUTS.write });
}

/** Body data (onboarding / Settings) -> profile with the calculated goal and its explanation. */
export function saveBody(body) {
  return request('/api/profile/body', { method: 'PUT', body, timeout: TIMEOUTS.write });
}

export function skipOnboarding() {
  return request('/api/profile/onboarding/skip', { method: 'POST', timeout: TIMEOUTS.write });
}

/** From "set by you" back to the calculated kcal goal. */
export function useCalculatedGoal() {
  return request('/api/profile/goal/calculated', { method: 'POST', timeout: TIMEOUTS.write });
}

export function scanLabel(photo, onProgress) {
  return upload('/api/scan/label', photo, { timeout: TIMEOUTS.labelScan, onProgress });
}

export function scanMeal(photo, onProgress) {
  return upload('/api/scan/meal', photo, { timeout: TIMEOUTS.mealScan, onProgress });
}

/** Packaged product by barcode (Open Food Facts). 404 -> ApiError with status 404 = not in the database. */
export function getProduct(barcode) {
  return request(`/api/products/${encodeURIComponent(barcode)}`);
}

/** Manual search: up to 10 USDA foods with values per 100 g. */
export function searchFoods(query) {
  return request(`/api/nutrition/search?q=${encodeURIComponent(query)}`, { timeout: TIMEOUTS.calculate });
}

/** Typed description ("two eggs and a banana") -> same shape as scanMeal; models.vision is null. */
export function describeMeal(text) {
  return request('/api/scan/text', { method: 'POST', body: { text }, timeout: TIMEOUTS.describe });
}

/**
 * items: [{ name, grams, usdaFdcId?, pickedFor? }]. `pickedFor` = the search term the AI's
 * USDA pick belongs to; if the user renamed the food, the backend ignores the old pick.
 */
export function calculate(items) {
  return request('/api/nutrition/calculate', { method: 'POST', body: { items }, timeout: TIMEOUTS.calculate });
}
