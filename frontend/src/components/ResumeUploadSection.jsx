import { useState } from 'react';

const MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024;

function formatBytes(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) {
    return '0 B';
  }
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`;
  }
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

function ResumeUploadSection({ extraction, loading, error, onExtract, disabled }) {
  const [selectedFile, setSelectedFile] = useState(null);
  const [validationError, setValidationError] = useState('');
  const [showText, setShowText] = useState(false);

  const handleFileChange = (event) => {
    const file = event.target.files && event.target.files[0];
    setValidationError('');

    if (!file) {
      setSelectedFile(null);
      return;
    }

    if (!file.name.toLowerCase().endsWith('.pdf')) {
      setSelectedFile(null);
      setValidationError('Please select a PDF file (.pdf).');
      return;
    }

    if (file.size === 0) {
      setSelectedFile(null);
      setValidationError('The selected PDF file is empty.');
      return;
    }

    if (file.size > MAX_FILE_SIZE_BYTES) {
      setSelectedFile(null);
      setValidationError('File size exceeds the 5 MB limit.');
      return;
    }

    setSelectedFile(file);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (!selectedFile) {
      setValidationError('Please choose a resume PDF before uploading.');
      return;
    }
    setValidationError('');
    await onExtract(selectedFile);
  };

  const displayedError = validationError || error;

  return (
    <section className="panel" aria-labelledby="resume-upload-title">
      <div className="panel-header">
        <div>
          <span className="step-pill">Step 1</span>
          <h2 id="resume-upload-title">Upload Resume (PDF)</h2>
        </div>
        {extraction && <span className="badge badge-up">Extracted</span>}
      </div>

      <p className="panel-subtitle">
        Upload a text-based PDF resume (max 5 MB). Files are processed in memory and not stored permanently.
      </p>

      <form onSubmit={handleSubmit} className="form-stack">
        <label className="file-drop" htmlFor="resume-pdf-input">
          <input
            id="resume-pdf-input"
            type="file"
            accept=".pdf,application/pdf"
            onChange={handleFileChange}
            disabled={loading || disabled}
          />
          <span className="file-drop-title">
            {selectedFile ? selectedFile.name : 'Choose a PDF resume'}
          </span>
          <span className="file-drop-hint">
            {selectedFile
              ? `${formatBytes(selectedFile.size)} selected`
              : 'PDF only · up to 5 MB'}
          </span>
        </label>

        {displayedError && (
          <p className="alert alert-error" role="alert">
            {displayedError}
          </p>
        )}

        <button
          type="submit"
          className="btn btn-primary"
          disabled={!selectedFile || loading || disabled}
        >
          {loading ? 'Extracting Text…' : extraction ? 'Re-extract Resume' : 'Upload & Extract Text'}
        </button>
      </form>

      {extraction && (
        <div className="meta-card">
          <dl className="meta-grid">
            <div>
              <dt>File</dt>
              <dd>{extraction.fileName}</dd>
            </div>
            <div>
              <dt>Size</dt>
              <dd>{formatBytes(extraction.fileSizeBytes)}</dd>
            </div>
            <div>
              <dt>Pages</dt>
              <dd>{extraction.pageCount}</dd>
            </div>
            <div>
              <dt>Characters</dt>
              <dd>{extraction.characterCount.toLocaleString()}</dd>
            </div>
          </dl>

          <button
            type="button"
            className="link-btn"
            onClick={() => setShowText((prev) => !prev)}
          >
            {showText ? 'Hide extracted text preview' : 'Preview extracted text'}
          </button>

          {showText && (
            <pre className="text-preview">{extraction.extractedText}</pre>
          )}
        </div>
      )}
    </section>
  );
}

export default ResumeUploadSection;
