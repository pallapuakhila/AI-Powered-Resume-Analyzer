package com.resumeanalyzer.dto;

public record ResumeExtractionResponse(
		String fileName,
		long fileSizeBytes,
		int pageCount,
		int characterCount,
		String extractedText
) {
}
