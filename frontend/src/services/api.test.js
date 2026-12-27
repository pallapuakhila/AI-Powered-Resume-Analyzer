import assert from 'node:assert/strict';
import test from 'node:test';
import {
  API_BASE_URL,
  ApiError,
  analyzeResume,
  buildErrorMessage,
  calculateSkillMatch,
  checkBackendHealth,
  createJobDescription,
  extractResumeText,
  generateSuggestions,
  getJobDescriptions,
} from './api.js';

function mockResponse(status, body) {
  return {
    ok: status >= 200 && status < 300,
    status,
    async text() {
      if (body === null || body === undefined) {
        return '';
      }
      return typeof body === 'string' ? body : JSON.stringify(body);
    },
  };
}

test('API_BASE_URL defaults to port 8081 without trailing slash', () => {
  assert.equal(API_BASE_URL, 'http://localhost:8081/api');
});

test('checkBackendHealth sends GET /health', async () => {
  let capturedUrl = '';
  let capturedMethod = '';

  const result = await checkBackendHealth(async (url, options) => {
    capturedUrl = url;
    capturedMethod = options.method;
    return mockResponse(200, { status: 'UP', service: 'AI-Powered Resume Analyzer & Job Matcher' });
  });

  assert.equal(capturedUrl, `${API_BASE_URL}/health`);
  assert.equal(capturedMethod, 'GET');
  assert.equal(result.status, 'UP');
});

test('extractResumeText sends multipart FormData with file field', async () => {
  let capturedUrl = '';
  let capturedBody = null;
  let capturedHeaders = null;
  const fakeFile = new Blob(['%PDF-1.4'], { type: 'application/pdf' });

  const result = await extractResumeText(fakeFile, async (url, options) => {
    capturedUrl = url;
    capturedBody = options.body;
    capturedHeaders = options.headers;
    return mockResponse(200, {
      fileName: 'resume.pdf',
      fileSizeBytes: 8,
      pageCount: 1,
      characterCount: 120,
      extractedText: 'Sample text',
    });
  });

  assert.equal(capturedUrl, `${API_BASE_URL}/resumes/extract`);
  assert.equal(capturedBody instanceof FormData, true);
  assert.equal(capturedBody.has('file'), true);
  assert.equal('Content-Type' in capturedHeaders, false);
  assert.equal(result.extractedText, 'Sample text');
});

test('createJobDescription trims fields and uses UTF-8 JSON content type', async () => {
  let capturedOptions = null;

  await createJobDescription(
    { title: '  Java Dev  ', description: '  Spring Boot & MySQL  ' },
    async (_url, options) => {
      capturedOptions = options;
      return mockResponse(201, { id: 1, title: 'Java Dev', description: 'Spring Boot & MySQL' });
    }
  );

  assert.equal(capturedOptions.method, 'POST');
  assert.equal(capturedOptions.headers['Content-Type'], 'application/json; charset=utf-8');
  assert.deepEqual(JSON.parse(capturedOptions.body), {
    title: 'Java Dev',
    description: 'Spring Boot & MySQL',
  });
});

test('getJobDescriptions returns list from GET /job-descriptions', async () => {
  const result = await getJobDescriptions(async (url) => {
    assert.equal(url, `${API_BASE_URL}/job-descriptions`);
    return mockResponse(200, [{ id: 1, title: 'Backend Developer' }]);
  });

  assert.equal(result.length, 1);
  assert.equal(result[0].id, 1);
});

test('analyzeResume sends exact backend payload fields with UTF-8 JSON', async () => {
  let capturedBody = null;
  let capturedHeaders = null;

  await analyzeResume(
    { jobDescriptionId: '1', resumeText: 'Alex\u00A0Sample — Java' },
    async (url, options) => {
      assert.equal(url, `${API_BASE_URL}/analysis`);
      capturedHeaders = options.headers;
      capturedBody = JSON.parse(options.body);
      return mockResponse(200, { relevantSkills: ['Java'] });
    }
  );

  assert.equal(capturedHeaders['Content-Type'], 'application/json; charset=utf-8');
  assert.deepEqual(capturedBody, {
    jobDescriptionId: 1,
    resumeText: 'Alex\u00A0Sample — Java',
  });
});

test('calculateSkillMatch sends candidateSkills and numeric jobDescriptionId', async () => {
  let capturedBody = null;

  await calculateSkillMatch(
    { jobDescriptionId: 1, candidateSkills: ['Java', 'Spring Boot'] },
    async (url, options) => {
      assert.equal(url, `${API_BASE_URL}/skill-match`);
      capturedBody = JSON.parse(options.body);
      return mockResponse(200, { matchPercentage: 83.3 });
    }
  );

  assert.deepEqual(capturedBody, {
    jobDescriptionId: 1,
    candidateSkills: ['Java', 'Spring Boot'],
  });
});

test('generateSuggestions defaults null missingSkills to empty array', async () => {
  let capturedBody = null;

  await generateSuggestions(
    { jobDescriptionId: 1, resumeText: 'Java dev', missingSkills: null },
    async (url, options) => {
      assert.equal(url, `${API_BASE_URL}/suggestions`);
      capturedBody = JSON.parse(options.body);
      return mockResponse(200, { missingSkillRecommendations: [] });
    }
  );

  assert.deepEqual(capturedBody, {
    jobDescriptionId: 1,
    resumeText: 'Java dev',
    missingSkills: [],
  });
});

test('throws ApiError with backend message on non-2xx responses', async () => {
  await assert.rejects(
    () =>
      analyzeResume(
        { jobDescriptionId: 1, resumeText: 'Resume' },
        async () =>
          mockResponse(429, {
            status: 429,
            error: 'Too Many Requests',
            message: 'Gemini API rate limit exceeded. Please wait and try again.',
          })
      ),
    (err) => {
      assert.equal(err instanceof ApiError, true);
      assert.equal(err.status, 429);
      assert.equal(err.errorCode, 'Too Many Requests');
      assert.match(err.message, /rate limit/i);
      return true;
    }
  );
});

test('throws ApiError with friendly message on network failure', async () => {
  await assert.rejects(
    () =>
      checkBackendHealth(async () => {
        throw new TypeError('Failed to fetch');
      }),
    (err) => {
      assert.equal(err instanceof ApiError, true);
      assert.equal(err.status, 0);
      assert.equal(err.errorCode, 'NETWORK_ERROR');
      assert.match(err.message, /Unable to reach the backend/i);
      return true;
    }
  );
});

test('buildErrorMessage provides clear fallback messages by HTTP status', () => {
  assert.match(buildErrorMessage(413, null), /5 MB/);
  assert.match(buildErrorMessage(415, null), /PDF/);
  assert.match(buildErrorMessage(503, null), /GEMINI_API_KEY/);
  assert.match(buildErrorMessage(504, null), /timed out/i);
  assert.equal(buildErrorMessage(400, { message: 'Custom field error.' }), 'Custom field error.');
});
