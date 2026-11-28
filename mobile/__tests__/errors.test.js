import { ApiError, errorFromResponse, offlineError, timeoutError } from '../lib/errors';

describe('errorFromResponse', () => {
  it('explains the daily AI quota and hides Retry', () => {
    const e = errorFromResponse(503, { error: 'AI_QUOTA_EXCEEDED', message: 'x' });
    expect(e).toBeInstanceOf(ApiError);
    expect(e.kind).toBe('quota');
    expect(e.retryable).toBe(false);
    expect(e.message).toContain('midnight UTC');
  });

  it('treats a busy server as retryable and keeps Retry-After', () => {
    const e = errorFromResponse(429, { error: 'SERVER_BUSY', message: 'x' }, '5');
    expect(e.kind).toBe('busy');
    expect(e.retryable).toBe(true);
    expect(e.retryAfterSeconds).toBe(5);
  });

  it('keeps the backend sentence that names the failing service', () => {
    const e = errorFromResponse(502, { error: 'EXTERNAL_API_ERROR', message: 'Open Food Facts is busy right now. Try again in a minute.' });
    expect(e.kind).toBe('external');
    expect(e.message).toBe('Open Food Facts is busy right now. Try again in a minute.');
    expect(e.retryable).toBe(true);
    expect(errorFromResponse(502, { error: 'EXTERNAL_API_ERROR' }).message).toContain('outside service');
  });

  it('names the wait for the rate limit', () => {
    const e = errorFromResponse(429, { error: 'TOO_MANY_REQUESTS' }, '42');
    expect(e.message).toContain('Wait 42 seconds');
  });

  it("shows the backend's own sentence for bad input (e.g. not a label)", () => {
    const e = errorFromResponse(400, { error: 'BAD_INPUT', message: 'No nutrition values found on this photo.' });
    expect(e.message).toBe('No nutrition values found on this photo.');
    expect(e.retryable).toBe(false);
  });

  it('points at the app key on 401', () => {
    const e = errorFromResponse(401, { error: 'UNAUTHORIZED', message: 'Missing or wrong X-App-Key header.' });
    expect(e.kind).toBe('config');
    expect(e.message).toContain('EXPO_PUBLIC_APP_KEY');
  });

  it('never shows raw details for unknown server errors', () => {
    const e = errorFromResponse(500, null);
    expect(e.message).toBe('Something went wrong on the server. Try again.');
    expect(e.retryable).toBe(true);
  });
});

describe('network failures', () => {
  it('blames a sleeping server on timeout and allows Retry', () => {
    expect(timeoutError().message).toContain('asleep');
    expect(timeoutError().retryable).toBe(true);
  });
  it('mentions the connection when offline', () => {
    expect(offlineError().message).toContain('internet connection');
  });
});
