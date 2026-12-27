function SkillMatchResults({ skillMatch, loading, error, canRun, hasAnalysis, onRetry }) {
  const percentage = skillMatch ? Math.max(0, Math.min(100, Number(skillMatch.matchPercentage) || 0)) : 0;
  const scoreTone =
    percentage >= 75 ? 'score-high' : percentage >= 45 ? 'score-mid' : 'score-low';

  return (
    <section className="panel result-panel" aria-labelledby="skill-match-title">
      <div className="panel-header">
        <div>
          <span className="step-pill">Phase 5</span>
          <h2 id="skill-match-title">Skill Match Score</h2>
        </div>
        <div className="header-actions">
          {skillMatch && <span className="badge badge-up">Matched</span>}
          {hasAnalysis && (error || skillMatch || canRun) && (
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={onRetry}
              disabled={loading || !canRun}
            >
              {loading ? 'Matching…' : error ? 'Retry Skill Match' : skillMatch ? 'Re-run' : 'Run Skill Match'}
            </button>
          )}
        </div>
      </div>

      {loading && (
        <div className="loading-state" role="status">
          <span className="spinner" aria-hidden="true" />
          <span>Extracting required job skills and calculating deterministic match score…</span>
        </div>
      )}

      {!loading && error && (
        <div className="alert alert-error" role="alert">
          <p>{error}</p>
        </div>
      )}

      {!loading && !error && !skillMatch && (
        <p className="empty-state">
          {hasAnalysis && !canRun
            ? 'Resume analysis returned no relevant skills to match against the job description.'
            : 'Completes right after resume analysis using the extracted relevant skills.'}
        </p>
      )}

      {skillMatch && (
        <div className="result-content">
          <div className="score-hero">
            <div
              className={`score-ring ${scoreTone}`}
              style={{ '--percent': `${percentage}%` }}
              aria-label={`Skill match percentage ${percentage}%`}
            >
              <div className="score-ring-inner">
                <span className="score-value">{percentage}%</span>
                <span className="score-label">Match</span>
              </div>
            </div>

            <div className="score-meta">
              <p className="score-summary">
                Matched <strong>{skillMatch.matchedSkillCount}</strong> of{' '}
                <strong>{skillMatch.totalRequiredSkills}</strong> required skills
                {skillMatch.missingSkillCount > 0
                  ? ` (${skillMatch.missingSkillCount} missing).`
                  : ' — full skill match.'}
              </p>
              <p className="muted-sm">
                Formula: <code>{skillMatch.formula}</code>
              </p>
              {skillMatch.evaluatedAt && (
                <p className="muted-sm">
                  Model: <code>{skillMatch.model}</code> ·{' '}
                  {new Date(skillMatch.evaluatedAt).toLocaleString()}
                </p>
              )}
            </div>
          </div>

          <div className="two-col-lists">
            <div className="sub-section info-box info-box-positive">
              <h3>Matched Skills ({skillMatch.matchedSkills.length})</h3>
              {skillMatch.matchedSkills.length > 0 ? (
                <ul className="chip-list">
                  {skillMatch.matchedSkills.map((skill, index) => (
                    <li key={`${skill}-${index}`} className="chip chip-matched">
                      {skill}
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="hint-text">No required skills matched yet.</p>
              )}
            </div>

            <div className="sub-section info-box info-box-danger">
              <h3>Missing Skills ({skillMatch.missingSkills.length})</h3>
              {skillMatch.missingSkills.length > 0 ? (
                <ul className="chip-list">
                  {skillMatch.missingSkills.map((skill, index) => (
                    <li key={`${skill}-${index}`} className="chip chip-missing">
                      {skill}
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="hint-text">No missing skills — every extracted requirement matched.</p>
              )}
            </div>
          </div>

          <div className="sub-section">
            <h3>Required Job Skills ({skillMatch.requiredSkills.length})</h3>
            {skillMatch.requiredSkills.length > 0 ? (
              <ul className="chip-list">
                {skillMatch.requiredSkills.map((skill, index) => (
                  <li key={`${skill}-${index}`} className="chip chip-neutral">
                    {skill}
                  </li>
                ))}
              </ul>
            ) : (
              <p className="hint-text">No required skills were extracted from this job description.</p>
            )}
          </div>
        </div>
      )}
    </section>
  );
}

export default SkillMatchResults;
