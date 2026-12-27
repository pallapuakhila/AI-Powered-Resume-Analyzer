function SuggestionsResults({ suggestions, loading, error, canRun, onRetry }) {
  return (
    <section className="panel result-panel" aria-labelledby="suggestions-title">
      <div className="panel-header">
        <div>
          <span className="step-pill">Phase 6</span>
          <h2 id="suggestions-title">Suggestions &amp; Interview Prep</h2>
        </div>
        <div className="header-actions">
          {suggestions && <span className="badge badge-up">Ready</span>}
          {canRun && (error || suggestions || !loading) && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={onRetry}
              disabled={loading || !canRun}
            >
              {loading
                ? 'Generating…'
                : error
                  ? 'Retry Suggestions'
                  : suggestions
                    ? 'Re-run'
                    : 'Generate Suggestions'}
            </button>
          )}
        </div>
      </div>

      {loading && (
        <div className="loading-state" role="status">
          <span className="spinner" aria-hidden="true" />
          <span>Generating tailored resume tips and interview questions with Gemini…</span>
        </div>
      )}

      {!loading && error && (
        <div className="alert alert-error" role="alert">
          <p>{error}</p>
        </div>
      )}

      {!loading && !error && !suggestions && (
        <p className="empty-state">
          Completes after skill matching to produce tailored resume suggestions, missing-skill recommendations, and interview questions with answer guidance.
        </p>
      )}

      {suggestions && (
        <div className="result-content">
          <div className="meta-bar">
            <span>
              <strong>Model:</strong> <code>{suggestions.model}</code>
            </span>
            {suggestions.generatedAt && (
              <span>{new Date(suggestions.generatedAt).toLocaleString()}</span>
            )}
          </div>

          <div className="sub-section">
            <h3>Resume Improvement Suggestions</h3>
            {suggestions.resumeImprovementSuggestions.length > 0 ? (
              <ul className="clean-list">
                {suggestions.resumeImprovementSuggestions.map((tip, index) => (
                  <li key={index}>{tip}</li>
                ))}
              </ul>
            ) : (
              <p className="hint-text">No additional improvement suggestions returned.</p>
            )}
          </div>

          <div className="sub-section">
            <h3>Missing-Skill Recommendations</h3>
            {suggestions.missingSkillRecommendations.length > 0 ? (
              <div className="card-list">
                {suggestions.missingSkillRecommendations.map((item, index) => (
                  <article key={`${item.skill}-${index}`} className="mini-card">
                    <span className="chip chip-missing">{item.skill}</span>
                    <p>{item.recommendation}</p>
                  </article>
                ))}
              </div>
            ) : (
              <p className="info-box info-box-positive hint-text">
                No missing skills identified — you matched all extracted requirements!
              </p>
            )}
          </div>

          <div className="sub-section">
            <h3>Interview Questions ({suggestions.interviewQuestions.length})</h3>
            {suggestions.interviewQuestions.length > 0 ? (
              <div className="qa-list">
                {suggestions.interviewQuestions.map((item, index) => (
                  <details key={index} className="qa-item">
                    <summary className="qa-summary">
                      <span className="qa-index">Q{index + 1}</span>
                      <span className="qa-question">{item.question}</span>
                      <span className="badge badge-category">{item.category}</span>
                    </summary>
                    <div className="qa-answer">
                      <span className="qa-answer-label">Answer Guidance</span>
                      <p>{item.answerGuidance}</p>
                    </div>
                  </details>
                ))}
              </div>
            ) : (
              <p className="hint-text">No interview questions generated.</p>
            )}
          </div>
        </div>
      )}
    </section>
  );
}

export default SuggestionsResults;
