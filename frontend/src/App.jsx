import { useCallback, useEffect, useState } from 'react';
import AnalysisResults from './components/AnalysisResults.jsx';
import JobDescriptionSection from './components/JobDescriptionSection.jsx';
import ResumeUploadSection from './components/ResumeUploadSection.jsx';
import SkillMatchResults from './components/SkillMatchResults.jsx';
import SuggestionsResults from './components/SuggestionsResults.jsx';
import {
  analyzeResume,
  calculateSkillMatch,
  checkBackendHealth,
  createJobDescription,
  extractResumeText,
  generateSuggestions,
  getJobDescriptions,
} from './services/api.js';

function getErrorMessage(err, fallback) {
  return err instanceof Error && err.message ? err.message : fallback;
}

function App() {
  // Phase 1: Backend Health
  const [health, setHealth] = useState(null);
  const [healthLoading, setHealthLoading] = useState(true);
  const [healthError, setHealthError] = useState('');

  // Phase 2: Resume Upload & Text Extraction
  const [extraction, setExtraction] = useState(null);
  const [extractLoading, setExtractLoading] = useState(false);
  const [extractError, setExtractError] = useState('');

  // Phase 3: Job Descriptions
  const [jobDescriptions, setJobDescriptions] = useState([]);
  const [selectedJobId, setSelectedJobId] = useState('');
  const [jobsLoading, setJobsLoading] = useState(true);
  const [jobsError, setJobsError] = useState('');
  const [jobCreating, setJobCreating] = useState(false);
  const [jobCreateError, setJobCreateError] = useState('');

  // Phase 4: Resume Analysis
  const [analysis, setAnalysis] = useState(null);
  const [analysisLoading, setAnalysisLoading] = useState(false);
  const [analysisError, setAnalysisError] = useState('');

  // Phase 5: Skill Match
  const [skillMatch, setSkillMatch] = useState(null);
  const [skillMatchLoading, setSkillMatchLoading] = useState(false);
  const [skillMatchError, setSkillMatchError] = useState('');

  // Phase 6: Suggestions & Interview Prep
  const [suggestions, setSuggestions] = useState(null);
  const [suggestionsLoading, setSuggestionsLoading] = useState(false);
  const [suggestionsError, setSuggestionsError] = useState('');

  const [pipelineRunning, setPipelineRunning] = useState(false);

  const resetDownstreamResults = useCallback(() => {
    setAnalysis(null);
    setAnalysisError('');
    setSkillMatch(null);
    setSkillMatchError('');
    setSuggestions(null);
    setSuggestionsError('');
  }, []);

  const loadHealth = useCallback(async () => {
    setHealthLoading(true);
    setHealthError('');
    try {
      const data = await checkBackendHealth();
      setHealth(data);
    } catch (err) {
      setHealth(null);
      setHealthError(getErrorMessage(err, 'Unable to reach backend service.'));
    } finally {
      setHealthLoading(false);
    }
  }, []);

  const loadJobDescriptions = useCallback(async () => {
    setJobsLoading(true);
    setJobsError('');
    try {
      const data = await getJobDescriptions();
      const list = Array.isArray(data) ? data : [];
      setJobDescriptions(list);
      setSelectedJobId((current) => {
        if (current && list.some((job) => String(job.id) === String(current))) {
          return current;
        }
        return list.length > 0 ? String(list[0].id) : '';
      });
    } catch (err) {
      setJobsError(getErrorMessage(err, 'Failed to load saved job descriptions.'));
    } finally {
      setJobsLoading(false);
    }
  }, []);

  useEffect(() => {
    loadHealth();
    loadJobDescriptions();
  }, [loadHealth, loadJobDescriptions]);

  const handleExtractResume = async (file) => {
    setExtractLoading(true);
    setExtractError('');
    try {
      const data = await extractResumeText(file);
      setExtraction(data);
      resetDownstreamResults();
    } catch (err) {
      setExtractError(getErrorMessage(err, 'Failed to extract text from resume PDF.'));
    } finally {
      setExtractLoading(false);
    }
  };

  const handleSelectJob = (nextJobId) => {
    if (String(nextJobId) !== String(selectedJobId)) {
      setSelectedJobId(nextJobId);
      resetDownstreamResults();
    }
  };

  const handleCreateJob = async ({ title, description }) => {
    setJobCreating(true);
    setJobCreateError('');
    try {
      const saved = await createJobDescription({ title, description });
      setJobDescriptions((prev) => [saved, ...prev.filter((item) => item.id !== saved.id)]);
      setSelectedJobId(String(saved.id));
      resetDownstreamResults();
      return saved;
    } catch (err) {
      setJobCreateError(getErrorMessage(err, 'Failed to save job description.'));
      return null;
    } finally {
      setJobCreating(false);
    }
  };

  const runAnalysisStep = async (jobDescriptionId, resumeText) => {
    setAnalysisLoading(true);
    setAnalysisError('');
    try {
      const data = await analyzeResume({ jobDescriptionId, resumeText });
      setAnalysis(data);
      return data;
    } catch (err) {
      setAnalysisError(getErrorMessage(err, 'Resume analysis failed.'));
      return null;
    } finally {
      setAnalysisLoading(false);
    }
  };

  const runSkillMatchStep = async (jobDescriptionId, candidateSkills) => {
    setSkillMatchLoading(true);
    setSkillMatchError('');
    try {
      const data = await calculateSkillMatch({ jobDescriptionId, candidateSkills });
      setSkillMatch(data);
      return data;
    } catch (err) {
      setSkillMatchError(getErrorMessage(err, 'Skill matching failed.'));
      return null;
    } finally {
      setSkillMatchLoading(false);
    }
  };

  const runSuggestionsStep = async (jobDescriptionId, resumeText, missingSkills) => {
    setSuggestionsLoading(true);
    setSuggestionsError('');
    try {
      const data = await generateSuggestions({
        jobDescriptionId,
        resumeText,
        missingSkills,
      });
      setSuggestions(data);
      return data;
    } catch (err) {
      setSuggestionsError(getErrorMessage(err, 'Generating suggestions failed.'));
      return null;
    } finally {
      setSuggestionsLoading(false);
    }
  };

  const handleRunFullPipeline = async () => {
    if (!extraction || !extraction.extractedText || !selectedJobId) {
      return;
    }

    setPipelineRunning(true);
    resetDownstreamResults();

    try {
      const analysisResult = await runAnalysisStep(selectedJobId, extraction.extractedText);
      if (!analysisResult) {
        return;
      }

      const candidateSkills = Array.isArray(analysisResult.relevantSkills)
        ? analysisResult.relevantSkills
        : [];
      if (candidateSkills.length === 0) {
        setSkillMatchError(
          'Resume analysis returned no relevant skills, so skill matching was skipped.'
        );
        return;
      }

      const skillMatchResult = await runSkillMatchStep(selectedJobId, candidateSkills);
      if (!skillMatchResult) {
        return;
      }

      const missingSkills = Array.isArray(skillMatchResult.missingSkills)
        ? skillMatchResult.missingSkills
        : [];
      await runSuggestionsStep(selectedJobId, extraction.extractedText, missingSkills);
    } finally {
      setPipelineRunning(false);
    }
  };

  const handleRetryAnalysis = async () => {
    if (!extraction || !extraction.extractedText || !selectedJobId) {
      return;
    }
    setSkillMatch(null);
    setSkillMatchError('');
    setSuggestions(null);
    setSuggestionsError('');
    await runAnalysisStep(selectedJobId, extraction.extractedText);
  };

  const handleRetrySkillMatch = async () => {
    if (!selectedJobId || !analysis || !Array.isArray(analysis.relevantSkills) || analysis.relevantSkills.length === 0) {
      return;
    }
    setSuggestions(null);
    setSuggestionsError('');
    await runSkillMatchStep(selectedJobId, analysis.relevantSkills);
  };

  const handleRetrySuggestions = async () => {
    if (!extraction || !extraction.extractedText || !selectedJobId || !skillMatch) {
      return;
    }
    const missingSkills = Array.isArray(skillMatch.missingSkills)
      ? skillMatch.missingSkills
      : [];
    await runSuggestionsStep(selectedJobId, extraction.extractedText, missingSkills);
  };

  const anyBusy =
    pipelineRunning ||
    extractLoading ||
    jobCreating ||
    analysisLoading ||
    skillMatchLoading ||
    suggestionsLoading;

  const canRunPipeline = Boolean(extraction && extraction.extractedText && selectedJobId);
  const canRunAnalysis = canRunPipeline;
  const canRunSkillMatch = Boolean(
    selectedJobId &&
      analysis &&
      Array.isArray(analysis.relevantSkills) &&
      analysis.relevantSkills.length > 0
  );
  const canRunSuggestions = Boolean(extraction && extraction.extractedText && selectedJobId && skillMatch);

  return (
    <div className="app-shell">
      <header className="top-bar">
        <div className="brand">
          <p className="eyebrow">AI-Powered Career Workspace</p>
          <h1>Resume Analyzer &amp; Job Matcher</h1>
          <p className="subtitle">
            Upload a resume PDF, pick or add a job description, and run real Gemini analysis, deterministic skill matching, and interview prep.
          </p>
        </div>

        <div className="health-widget" role="status" aria-live="polite">
          <span
            className={`badge ${
              healthLoading ? 'badge-loading' : health ? 'badge-up' : 'badge-down'
            }`}
          >
            {healthLoading ? 'Checking API…' : health ? 'API Online' : 'API Offline'}
          </span>
          <button
            type="button"
            className="link-btn"
            onClick={loadHealth}
            disabled={healthLoading}
          >
            Recheck
          </button>
          {healthError && (
            <span className="health-error" title={healthError}>
              {healthError}
            </span>
          )}
        </div>
      </header>

      <main className="workspace">
        <div className="input-grid">
          <ResumeUploadSection
            extraction={extraction}
            loading={extractLoading}
            error={extractError}
            onExtract={handleExtractResume}
            disabled={pipelineRunning}
          />

          <JobDescriptionSection
            jobDescriptions={jobDescriptions}
            selectedJobId={selectedJobId}
            onSelectJob={handleSelectJob}
            loadingList={jobsLoading}
            listError={jobsError}
            onRefreshList={loadJobDescriptions}
            creating={jobCreating}
            createError={jobCreateError}
            onCreateJob={handleCreateJob}
            disabled={pipelineRunning}
          />
        </div>

        <section className="action-bar" aria-label="Analysis controls">
          <div className="action-summary">
            <span className={`check-item ${extraction ? 'check-done' : ''}`}>
              {extraction ? '✓' : '1'} Resume ready
            </span>
            <span className={`check-item ${selectedJobId ? 'check-done' : ''}`}>
              {selectedJobId ? '✓' : '2'} Job selected
            </span>
            <span className={`check-item ${analysis && skillMatch && suggestions ? 'check-done' : ''}`}>
              {analysis && skillMatch && suggestions ? '✓' : '3'} Results generated
            </span>
          </div>

          <button
            type="button"
            className="btn btn-primary btn-lg"
            onClick={handleRunFullPipeline}
            disabled={!canRunPipeline || anyBusy}
          >
            {pipelineRunning
              ? 'Running Analysis Pipeline…'
              : analysis || skillMatch || suggestions
                ? 'Re-run Full Analysis'
                : 'Analyze, Match & Get Prep'}
          </button>
        </section>

        <div className="results-stack">
          <AnalysisResults
            analysis={analysis}
            loading={analysisLoading}
            error={analysisError}
            canRun={canRunAnalysis && !pipelineRunning}
            onRetry={handleRetryAnalysis}
          />

          <SkillMatchResults
            skillMatch={skillMatch}
            loading={skillMatchLoading}
            error={skillMatchError}
            canRun={canRunSkillMatch && !pipelineRunning}
            hasAnalysis={Boolean(analysis)}
            onRetry={handleRetrySkillMatch}
          />

          <SuggestionsResults
            suggestions={suggestions}
            loading={suggestionsLoading}
            error={suggestionsError}
            canRun={canRunSuggestions && !pipelineRunning}
            onRetry={handleRetrySuggestions}
          />
        </div>
      </main>
    </div>
  );
}

export default App;
