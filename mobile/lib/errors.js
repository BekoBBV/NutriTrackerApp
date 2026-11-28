// Turns every way a backend call can fail into one ApiError with a sentence a person can act on.
// Pure (no React, no network), so every message is unit-tested.

export class ApiError extends Error {
  /**
   * @param kind    what went wrong, for screens that react differently (e.g. 'quota' hides Retry)
   * @param message the sentence shown to the user
   * @param retryable whether a Retry button makes sense
   */
  constructor(kind, message, { status = null, retryable = true, retryAfterSeconds = null } = {}) {
    super(message);
    this.name = 'ApiError';
    this.kind = kind;
    this.status = status;
    this.retryable = retryable;
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

/** No answer within the time limit: on Render's free plan this usually means the server was asleep. */
export function timeoutError() {
  return new ApiError(
    'timeout',
    "The server didn't answer in time. If it was asleep, it should be awake now. Try again.",
  );
}

export function offlineError() {
  return new ApiError('offline', "Can't reach the server. Check your internet connection and try again.");
}

export function configError() {
  return new ApiError(
    'config',
    'The app is missing its server settings (EXPO_PUBLIC_API_URL and EXPO_PUBLIC_APP_KEY).',
    { retryable: false },
  );
}

/**
 * Maps a non-2xx answer to an ApiError.
 * @param status      HTTP status
 * @param body        parsed JSON body ({error, message}) or null
 * @param retryAfter  the Retry-After header value, if any
 */
export function errorFromResponse(status, body, retryAfter) {
  const code = body?.error;
  const serverMessage = typeof body?.message === 'string' ? body.message : null;
  const wait = Number.parseInt(retryAfter, 10);
  const retryAfterSeconds = Number.isFinite(wait) ? wait : null;

  switch (code) {
    case 'UNAUTHORIZED':
      return new ApiError('config', "The app key doesn't match the server. Check EXPO_PUBLIC_APP_KEY.", {
        status,
        retryable: false,
      });
    case 'AI_QUOTA_EXCEEDED':
      return new ApiError(
        'quota',
        "Today's free AI limit is used up. It resets at midnight UTC (02:00 in Bulgaria). " +
          'Food you already logged is safe.',
        { status, retryable: false },
      );
    case 'SERVER_BUSY':
      // The backend says what is busy (AI scans, or barcode lookups this minute).
      return new ApiError('busy', serverMessage ?? 'The server is busy. Try again in a few seconds.', {
        status,
        retryAfterSeconds,
      });
    case 'TOO_MANY_REQUESTS':
      return new ApiError(
        'busy',
        `Too many requests in one minute. Wait ${retryAfterSeconds ?? 60} seconds and try again.`,
        { status, retryAfterSeconds },
      );
    case 'FILE_TOO_LARGE':
      return new ApiError('bad-input', 'The photo is too large. Try again with a smaller photo.', {
        status,
        retryable: false,
      });
    case 'NOT_FOUND':
      // The backend writes these for people too ("This product isn't in Open Food Facts…").
      return new ApiError('not-found', serverMessage ?? 'That entry no longer exists.', {
        status,
        retryable: false,
      });
    case 'BAD_INPUT':
      // Our backend writes these for people ("No nutrition values found on this photo..."), so show them.
      return new ApiError('bad-input', serverMessage ?? 'The server could not use this input.', {
        status,
        retryable: false,
      });
    case 'EXTERNAL_API_ERROR':
      // The backend names the service ("Open Food Facts is busy right now…"); a fixed text blamed
      // "the AI or USDA" even for Open Food Facts (code review, Phase 8).
      return new ApiError(
        'external',
        serverMessage ?? 'An outside service did not answer properly. Try again in a moment.',
        { status },
      );
    default:
      if (status >= 500) {
        return new ApiError('server', 'Something went wrong on the server. Try again.', { status });
      }
      return new ApiError('server', serverMessage ?? `Unexpected answer from the server (HTTP ${status}).`, {
        status,
        retryable: false,
      });
  }
}
