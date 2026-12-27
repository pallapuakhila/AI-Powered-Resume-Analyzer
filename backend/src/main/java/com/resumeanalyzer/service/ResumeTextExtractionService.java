package com.resumeanalyzer.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.resumeanalyzer.dto.ResumeExtractionResponse;
import com.resumeanalyzer.exception.InvalidResumeException;

@Service
public class ResumeTextExtractionService {

	private static final byte[] PDF_MAGIC_HEADER = "%PDF-".getBytes(StandardCharsets.US_ASCII);
	private static final String PDF_CONTENT_TYPE = "application/pdf";
	private static final String OCTET_STREAM_CONTENT_TYPE = "application/octet-stream";
	private static final HttpStatus STATUS_CONTENT_TOO_LARGE = HttpStatus.valueOf(413);

	private final long maxFileSizeBytes;

	public ResumeTextExtractionService(
			@Value("${app.resume.max-file-size-bytes:5242880}") long maxFileSizeBytes) {
		this.maxFileSizeBytes = maxFileSizeBytes;
	}

	public ResumeExtractionResponse extractText(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new InvalidResumeException(
					HttpStatus.BAD_REQUEST,
					"Uploaded file is empty. Please upload a valid PDF resume."
			);
		}

		if (file.getSize() > maxFileSizeBytes) {
			long maxSizeMb = Math.max(1, maxFileSizeBytes / (1024 * 1024));
			throw new InvalidResumeException(
					STATUS_CONTENT_TOO_LARGE,
					"File size exceeds the maximum allowed limit of " + maxSizeMb + " MB."
			);
		}

		String safeFileName = sanitizeFileName(file.getOriginalFilename());
		validatePdfMetadata(safeFileName, file.getContentType());

		byte[] fileBytes = readBytes(file);
		validatePdfSignature(fileBytes);

		try (PDDocument document = Loader.loadPDF(fileBytes)) {
			if (document.isEncrypted()) {
				throw new InvalidResumeException(
						HttpStatus.BAD_REQUEST,
						"Password-protected PDF files are not supported."
				);
			}

			PDFTextStripper stripper = new PDFTextStripper();
			String rawText = stripper.getText(document);
			String normalizedText = rawText == null ? "" : rawText.replace("\r\n", "\n").trim();

			if (normalizedText.isBlank()) {
				throw new InvalidResumeException(
						HttpStatus.BAD_REQUEST,
						"No extractable text was found in the uploaded PDF. Scanned or image-only PDFs are not supported."
				);
			}

			return new ResumeExtractionResponse(
					safeFileName,
					file.getSize(),
					document.getNumberOfPages(),
					normalizedText.length(),
					normalizedText
			);
		} catch (InvalidResumeException ex) {
			throw ex;
		} catch (InvalidPasswordException ex) {
			throw new InvalidResumeException(
					HttpStatus.BAD_REQUEST,
					"Password-protected PDF files are not supported.",
					ex
			);
		} catch (IOException ex) {
			throw new InvalidResumeException(
					HttpStatus.BAD_REQUEST,
					"Invalid or corrupted PDF file. Unable to extract text.",
					ex
			);
		} catch (RuntimeException ex) {
			throw new InvalidResumeException(
					HttpStatus.BAD_REQUEST,
					"Unable to process the uploaded PDF file. Please verify the file is valid.",
					ex
			);
		}
	}

	private void validatePdfMetadata(String fileName, String contentType) {
		if (!fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
			throw new InvalidResumeException(
					HttpStatus.UNSUPPORTED_MEDIA_TYPE,
					"Only PDF files (.pdf) are supported."
			);
		}

		if (contentType != null && !contentType.isBlank()) {
			String normalizedContentType = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
			if (!PDF_CONTENT_TYPE.equals(normalizedContentType)
					&& !OCTET_STREAM_CONTENT_TYPE.equals(normalizedContentType)) {
				throw new InvalidResumeException(
						HttpStatus.UNSUPPORTED_MEDIA_TYPE,
						"Invalid file content type '" + normalizedContentType + "'. Expected 'application/pdf'."
				);
			}
		}
	}

	private byte[] readBytes(MultipartFile file) {
		try {
			return file.getBytes();
		} catch (IOException ex) {
			throw new InvalidResumeException(
					HttpStatus.BAD_REQUEST,
					"Failed to read the uploaded file.",
					ex
			);
		}
	}

	private void validatePdfSignature(byte[] fileBytes) {
		if (fileBytes.length < PDF_MAGIC_HEADER.length) {
			throw new InvalidResumeException(
					HttpStatus.UNSUPPORTED_MEDIA_TYPE,
					"Uploaded file is not a valid PDF document."
			);
		}

		for (int i = 0; i < PDF_MAGIC_HEADER.length; i++) {
			if (fileBytes[i] != PDF_MAGIC_HEADER[i]) {
				throw new InvalidResumeException(
						HttpStatus.UNSUPPORTED_MEDIA_TYPE,
						"Uploaded file is not a valid PDF document."
				);
			}
		}
	}

	private String sanitizeFileName(String originalFilename) {
		if (originalFilename == null || originalFilename.isBlank()) {
			return "resume.pdf";
		}
		String trimmed = originalFilename.trim();
		int lastSlash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
		String baseName = lastSlash >= 0 ? trimmed.substring(lastSlash + 1) : trimmed;
		return baseName.isBlank() ? "resume.pdf" : baseName;
	}
}
