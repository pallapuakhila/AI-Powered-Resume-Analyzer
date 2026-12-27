function AnalysisResults({ analysis, loading, error, canRun, onRetry }) {
  return (
    <section className="panel result-panel" aria-labelledby="analysis-title">
      <div className="panel-header">
        <div>
          <span className="step-pill">Phase 4</span>
          <h2 id="analysis-title">Resume Analysis</h2>
        </div>
        <div className="header-actions">
          {analysis && <span className="badge badge-up">Completed</span>}
          {(error || analysis) && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={onRetry}
              disabled={loading || !canRun}
            >
              {loading ? 'Analyzing…' : error ? 'Retry Analysis' : 'Re-run'}
            </button>
          )}
        </div>
      </div>

      {loading && (
        <div className="loading-state" role="status">
          <span className="spinner" aria-hidden="true" />
          <span>Analyzing resume against job description with Gemini…</span>
        </div>
      )}

      {!loading && error && (
        <div className="alert alert-error" role="alert">
          <p>{error}</p>
        </div>
      )}

      {!loading && !error && !analysis && (
        <p className="empty-state">
          Upload a resume and select a job description, then run analysis to view candidate summary, skills, projects, and education fit.
        </p>
      )}

      {analysis && (
        <div className="result-content">
          <div className="meta-bar">
            <span>
              <strong>Role:</strong> {analysis.jobTitle}
            </span>
            <span>
              <strong>Model:</strong> <code>{analysis.model}</code>
            </span>
            {analysis.analyzedAt && (
              <span>{new Date(analysis.analyzedAt).toLocaleString()}</span>
            )}
          </div>

          <div className="sub-section">
            <h3>Candidate Summary</h3>
            <p>{analysis.candidateSummary}</p>
          </div>

          <div className="sub-section">
            <h3>Relevant Skills ({analysis.relevantSkills.length})</h3>
            {analysis.relevantSkills.length > 0 ? (
              <ul className="chip-list">
                {analysis.relevantSkills.map((skill, index) => (
                  <li key={`${skill}-${index}`} className="chip chip-neutral">
                    {skill}
                  </li>
                ))}
              </ul>
            ) : (
              <p className="hint-text">No relevant skills extracted from this resume.</p>
            )}
          </div>

          <div className="sub-section">
            <h3>Relevant Experience &amp; Projects</h3>
            {analysis.relevantExperienceProjects.length > 0 ? (
              <ul className="clean-list">
                {analysis.relevantExperienceProjects.map((item, index) => (
                  <li key={index}>{item}</li>
                ))}
              </ul>
            ) : (
              <p className="hint-text">No directly matching projects or experience listed.</p>
            )}
          </div>

          <div className="sub-section">
            <h3>Education Relevance</h3>
            <p>{analysis.educationRelevance}</p>
          </div>

          <div className="two-col-lists">
            <div className="sub-section info-box info-box-positive">
              <h3>Strengths</h3>
              {analysis.strengths.length > 0 ? (
                <ul className="clean-list">
                  {analysis.strengths.map((item, index) => (
                    <li key={index}>{item}</li>
                  ))}
                </ul>
              ) : (
                <p className="hint-text">None listed.</p>
              )}
            </div>

            <div className="sub-section info-box info-box-warning">
              <h3>Areas Needing Improvement</h3>
              {analysis.areasNeedingImprovement.length > 0 ? (
                <ul className="clean-list">
                  {analysis.areasNeedingImprovement.map((item, index) => (
                    <li key={index}>{item}</li>
                  ))}
                </ul>
              ) : (
                <p className="hint-text">None listed.</p>
              )}
            </div>
          </div>
        </div>
      )}
    </section>
  );
}

export default AnalysisResults;
