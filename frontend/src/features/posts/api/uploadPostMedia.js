// Sends one photo or video of a post to the server and reports progress.
// Feature: Pet Posts.
import { API_URL, ApiError, clearToken, getToken } from '@/lib/api';
import { POSTS_API } from '@/features/posts/utils/postFormat';

/**
 * Uploads one file as the raw request body (so videos are not limited by the server's 8 MB multipart limit) and
 * reports progress. Resolves to {type, url, publicId, contentType, size}; rejects with ApiError.
 */
export function uploadPostMedia(file, onProgress) {
  return new Promise((resolve, reject) => {
    // ===== IMPORTANT: sends the login token with the upload =====
    const xhr = new XMLHttpRequest();
    xhr.open('POST', `${API_URL}${POSTS_API}/media?filename=${encodeURIComponent(file.name)}`);
    const token = getToken();
    if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
    xhr.setRequestHeader('Content-Type', file.type);
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable && onProgress) onProgress(Math.round((e.loaded / e.total) * 100));
    };
    xhr.onerror = () => reject(new ApiError('Cannot reach the server. Is the backend running?', 0));
    xhr.onload = () => {
      let data = null;
      try {
        data = xhr.responseText ? JSON.parse(xhr.responseText) : null;
      } catch {
        data = null;
      }
      if (xhr.status === 401 && token) {
        clearToken();
        window.location.href = '/login';
      }
      if (xhr.status >= 200 && xhr.status < 300) resolve(data);
      else reject(new ApiError(data?.message || `Upload failed (${xhr.status})`, xhr.status, data?.fieldErrors || {}));
    };
    xhr.send(file);
  });
}
