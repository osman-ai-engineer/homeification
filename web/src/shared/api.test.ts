import { afterEach, expect, test, vi } from 'vitest';
import { api, ApiError } from './api';

afterEach(() => vi.unstubAllGlobals());

const answering = (body: string, status = 200) => vi.stubGlobal('fetch', vi.fn(async () => new Response(body, { status })));

test('a page of something else, sent as if all went well, is an error and not an empty answer', async () => {
  answering('<html>Please wait</html>');
  await expect(api.myRequests()).rejects.toEqual(new ApiError(200, 'Something went wrong. Please try again.'));
  await expect(api.uploadMyPhotos(1, 'Outlet', 2, [new File(['x'], 'a.png')])).rejects.toBeInstanceOf(ApiError);
});

test('a refusal keeps the words of the backend, and one without words gets ours', async () => {
  answering('{"message":"Type a name first."}', 400);
  await expect(api.myRequests()).rejects.toMatchObject({ status: 400, message: 'Type a name first.' });
  answering('<html>Bad gateway</html>', 502);
  await expect(api.myRequests()).rejects.toMatchObject({ status: 502, message: 'Something went wrong. Please try again.' });
});
