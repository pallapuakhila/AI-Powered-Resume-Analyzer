const rawBaseUrl =
  (typeof import.meta !== 'undefined' && import.meta.env && import.meta.env.VITE_API_BASE_URL) ||
  'http://localhost:8081/api';

const API_BASE_URL = rawBaseUrl.replace(/\/+$/, '');
const JSON_CONTENT_TYPE = 'application/json; charset=utf-8';

export class ApiError extends Error {
  constructor(message, status = 0, errorCode = '') {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.errorCode = errorCode;
  }
}

export function buildErrorMessage(status, payload, fallbackMessage) {
  if (payload && typeof payload.message === 'string' && payload.message.trim()) {
    return payload.message.trim();
  }
  if (fallbackMessage) {
    return fallbackMessage;
  }
  switch (status) {
    case 400:
      return 'Invalid request. Please check your inputs and try again.';
    case 404:
      return 'Requested resource was not found.';
    case 413:
      return 'Uploaded file exceeds the maximum allowed size of 5 MB.';
    case 415:
      return 'Unsupported file format. Please upload a valid PDF file.';
    case 429:
      return 'Gemini API rate limit reached. Please wait a moment and retry.';
    case 502:
      return 'AI service returned an invalid or unavailable response. Please retry.';
    case 503:
      return 'Backend AI service is unavailable. Verify GEMINI_API_KEY configuration.';
    case 504:
      return 'AI request timed out. Please retry.';
    default:
      return `Request failed with status ${status}.`;
  }
}

async function parseJsonSafe(response) {
  const text = await response.text();
  if (!text) {
    return null;
  }
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

async function request(path, options = {}, fetchImpl = fetch) {
  let response;
  try {
    response = await fetchImpl(`${API_BASE_URL}${path}`, options);
  } catch {
    throw new ApiError(
      `Unable to reach the backend at ${API_BASE_URL}. Make sure the Spring Boot server is running.`,
      0,
      'NETWORK_ERROR'
    );
  }

  const data = await parseJsonSafe(response);

  if (!response.ok) {
    const message = buildErrorMessage(response.status, data);
    const errorCode = data && typeof data.error === 'string' ? data.error : '';
    throw new ApiError(message, response.status, errorCode);
  }

  return data;
}

export function checkBackendHealth(fetchImpl = fetch) {
  return request(
    '/health',
    {
      method: 'GET',
      headers: {
        Accept: 'application/json',
      },
    },
    fetchImpl
  );
}

export function extractResumeText(file, fetchImpl = fetch) {
  const formData = new FormData();
  formData.append('file', file);

  return request(
    '/resumes/extract',
    {
      method: 'POST',
      headers: {
        Accept: 'application/json',
      },
      body: formData,
    },
    fetchImpl
  );
}

export function getJobDescriptions(fetchImpl = fetch) {
  return request(
    '/job-descriptions',
    {
      method: 'GET',
      headers: {
        Accept: 'application/json',
      },
    },
    fetchImpl
  );
}

export function createJobDescription({ title, description }, fetchImpl = fetch) {
  return request(
    '/job-descriptions',
    {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': JSON_CONTENT_TYPE,
      },
      body: JSON.stringify({
        title: title.trim(),
        description: description.trim(),
      }),
    },
    fetchImpl
  );
}

export function analyzeResume({ jobDescriptionId, resumeText }, fetchImpl = fetch) {
  return request(
    '/analysis',
    {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': JSON_CONTENT_TYPE,
      },
      body: JSON.stringify({
        jobDescriptionId: Number(jobDescriptionId),
        resumeText,
      }),
    },
    fetchImpl
  );
}

export function calculateSkillMatch({ jobDescriptionId, candidateSkills }, fetchImpl = fetch) {
  return request(
    '/skill-match',
    {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': JSON_CONTENT_TYPE,
      },
      body: JSON.stringify({
        jobDescriptionId: Number(jobDescriptionId),
        candidateSkills,
      }),
    },
    fetchImpl
  );
}

export function generateSuggestions({ jobDescriptionId, resumeText, missingSkills }, fetchImpl = fetch) {
  return request(
    '/suggestions',
    {
      method: 'POST',
      headers: {
        Accept: 'application/json',
        'Content-Type': JSON_CONTENT_TYPE,
      },
      body: JSON.stringify({
        jobDescriptionId: Number(jobDescriptionId),
        resumeText,
        missingSkills: Array.isArray(missingSkills) ? missingSkills : [],
      }),
    },
    fetchImpl
  );
}

export { API_BASE_URL };
