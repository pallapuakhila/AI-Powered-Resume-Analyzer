import { useState } from 'react';

function JobDescriptionSection({
  jobDescriptions,
  selectedJobId,
  onSelectJob,
  loadingList,
  listError,
  onRefreshList,
  creating,
  createError,
  onCreateJob,
  disabled,
}) {
  const [mode, setMode] = useState('select');
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [validationError, setValidationError] = useState('');

  const selectedJob = jobDescriptions.find(
    (job) => String(job.id) === String(selectedJobId)
  );

  const handleCreateSubmit = async (event) => {
    event.preventDefault();
    const trimmedTitle = title.trim();
    const trimmedDescription = description.trim();

    if (!trimmedTitle) {
      setValidationError('Job title is required.');
      return;
    }
    if (trimmedTitle.length > 200) {
      setValidationError('Job title must not exceed 200 characters.');
      return;
    }
    if (!trimmedDescription) {
      setValidationError('Job description is required.');
      return;
    }
    if (trimmedDescription.length > 20000) {
      setValidationError('Job description must not exceed 20,000 characters.');
      return;
    }

    setValidationError('');
    const saved = await onCreateJob({ title: trimmedTitle, description: trimmedDescription });
    if (saved) {
      setTitle('');
      setDescription('');
      setMode('select');
    }
  };

  return (
    <section className="panel" aria-labelledby="job-description-title">
      <div className="panel-header">
        <div>
          <span className="step-pill">Step 2</span>
          <h2 id="job-description-title">Job Description</h2>
        </div>
        {selectedJob && <span className="badge badge-up">Selected</span>}
      </div>

      <div className="tab-row" role="tablist" aria-label="Job description mode">
        <button
          type="button"
          role="tab"
          aria-selected={mode === 'select'}
          className={`tab-btn ${mode === 'select' ? 'tab-btn-active' : ''}`}
          onClick={() => {
            setMode('select');
            setValidationError('');
          }}
        >
          Saved Jobs ({jobDescriptions.length})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={mode === 'create'}
          className={`tab-btn ${mode === 'create' ? 'tab-btn-active' : ''}`}
          onClick={() => {
            setMode('create');
            setValidationError('');
          }}
        >
          + New Job Description
        </button>
      </div>

      {mode === 'select' ? (
        <div className="form-stack">
          <div className="field-row">
            <label htmlFor="saved-job-select" className="field-label">
              Choose a saved job description
            </label>
            <button
              type="button"
              className="link-btn"
              onClick={onRefreshList}
              disabled={loadingList || disabled}
            >
              {loadingList ? 'Refreshing…' : 'Refresh'}
            </button>
          </div>

          <select
            id="saved-job-select"
            className="input"
            value={selectedJobId}
            onChange={(event) => onSelectJob(event.target.value)}
            disabled={loadingList || jobDescriptions.length === 0 || disabled}
          >
            {jobDescriptions.length === 0 ? (
              <option value="">No saved job descriptions yet</option>
            ) : (
              <>
                <option value="">Select a job description…</option>
                {jobDescriptions.map((job) => (
                  <option key={job.id} value={String(job.id)}>
                    #{job.id} — {job.title}
                  </option>
                ))}
              </>
            )}
          </select>

          {listError && (
            <p className="alert alert-error" role="alert">
              {listError}
            </p>
          )}

          {jobDescriptions.length === 0 && !loadingList && !listError && (
            <p className="hint-text">
              Create your first job description using the <strong>+ New Job Description</strong> tab.
            </p>
          )}

          {selectedJob && (
            <div className="meta-card">
              <div className="meta-title-row">
                <strong>{selectedJob.title}</strong>
                <span className="muted-sm">
                  {selectedJob.createdAt
                    ? new Date(selectedJob.createdAt).toLocaleDateString()
                    : ''}
                </span>
              </div>
              <p className="jd-preview">{selectedJob.description}</p>
            </div>
          )}
        </div>
      ) : (
        <form onSubmit={handleCreateSubmit} className="form-stack">
          <div>
            <label htmlFor="job-title-input" className="field-label">
              Job Title
            </label>
            <input
              id="job-title-input"
              type="text"
              className="input"
              placeholder="e.g., Java Backend Developer"
              value={title}
              onChange={(event) => setTitle(event.target.value)}
              maxLength={200}
              disabled={creating || disabled}
            />
          </div>

          <div>
            <label htmlFor="job-desc-input" className="field-label">
              Job Description
            </label>
            <textarea
              id="job-desc-input"
              className="input textarea"
              rows={5}
              placeholder="Paste the required skills, responsibilities, and qualifications…"
              value={description}
              onChange={(event) => setDescription(event.target.value)}
              maxLength={20000}
              disabled={creating || disabled}
            />
            <span className="char-count">{description.length.toLocaleString()} / 20,000</span>
          </div>

          {(validationError || createError) && (
            <p className="alert alert-error" role="alert">
              {validationError || createError}
            </p>
          )}

          <button
            type="submit"
            className="btn btn-primary"
            disabled={creating || disabled}
          >
            {creating ? 'Saving…' : 'Save Job Description'}
          </button>
        </form>
      )}
    </section>
  );
}

export default JobDescriptionSection;
