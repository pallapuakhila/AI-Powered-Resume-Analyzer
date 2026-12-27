package com.resumeanalyzer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import com.resumeanalyzer.dto.ResumeExtractionResponse;
import com.resumeanalyzer.exception.InvalidResumeException;

class ResumeTextExtractionServiceTest {

	private static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;
	private final ResumeTextExtractionService service = new ResumeTextExtractionService(MAX_FILE_SIZE_BYTES);

	@Test
	void extractsTextFromValidMultiPagePdf() throws IOException {
		byte[] pdfBytes = createPdfWithText(
				"Jane Doe - Java Backend Developer",
				"Skills: Java, Spring Boot, MySQL, React"
		);
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"C:/fakepath/jane_resume.pdf",
				"application/pdf",
				pdfBytes
		);

		ResumeExtractionResponse response = service.extractText(file);

		assertThat(response.fileName()).isEqualTo("jane_resume.pdf");
		assertThat(response.fileSizeBytes()).isEqualTo(pdfBytes.length);
		assertThat(response.pageCount()).isEqualTo(2);
		assertThat(response.extractedText())
				.contains("Jane Doe - Java Backend Developer")
				.contains("Skills: Java, Spring Boot, MySQL, React");
		assertThat(response.characterCount()).isEqualTo(response.extractedText().length());
	}

	@Test
	void rejectsEmptyFile() {
		MockMultipartFile emptyFile = new MockMultipartFile(
				"file",
				"resume.pdf",
				"application/pdf",
				new byte[0]
		);

		assertThatThrownBy(() -> service.extractText(emptyFile))
				.isInstanceOf(InvalidResumeException.class)
				.hasMessageContaining("empty")
				.extracting(ex -> ((InvalidResumeException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void rejectsNonPdfExtension() {
		MockMultipartFile txtFile = new MockMultipartFile(
				"file",
				"resume.txt",
				"text/plain",
				"Java developer resume".getBytes(StandardCharsets.UTF_8)
		);

		assertThatThrownBy(() -> service.extractText(txtFile))
				.isInstanceOf(InvalidResumeException.class)
				.hasMessageContaining("Only PDF files")
				.extracting(ex -> ((InvalidResumeException) ex).getStatus())
				.isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
	}

	@Test
	void rejectsWrongContentType() {
		MockMultipartFile wrongType = new MockMultipartFile(
				"file",
				"resume.pdf",
				"text/plain",
				"not a pdf".getBytes(StandardCharsets.UTF_8)
		);

		assertThatThrownBy(() -> service.extractText(wrongType))
				.isInstanceOf(InvalidResumeException.class)
				.hasMessageContaining("content type")
				.extracting(ex -> ((InvalidResumeException) ex).getStatus())
				.isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
	}

	@Test
	void rejectsDisguisedNonPdfContent() {
		MockMultipartFile disguisedFile = new MockMultipartFile(
				"file",
				"resume.pdf",
				"application/pdf",
				"Plain text pretending to be a PDF".getBytes(StandardCharsets.UTF_8)
		);

		assertThatThrownBy(() -> service.extractText(disguisedFile))
				.isInstanceOf(InvalidResumeException.class)
				.hasMessageContaining("not a valid PDF")
				.extracting(ex -> ((InvalidResumeException) ex).getStatus())
				.isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
	}

	@Test
	void rejectsCorruptedPdf() {
		MockMultipartFile corrupted = new MockMultipartFile(
				"file",
				"corrupt.pdf",
				"application/pdf",
				"%PDF-1.4\n%%corrupted-content".getBytes(StandardCharsets.US_ASCII)
		);

		assertThatThrownBy(() -> service.extractText(corrupted))
				.isInstanceOf(InvalidResumeException.class)
				.hasMessageContaining("Invalid or corrupted PDF")
				.extracting(ex -> ((InvalidResumeException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void rejectsPdfWithNoExtractableText() throws IOException {
		byte[] blankPdf = createBlankPdf();
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"blank.pdf",
				"application/pdf",
				blankPdf
		);

		assertThatThrownBy(() -> service.extractText(file))
				.isInstanceOf(InvalidResumeException.class)
				.hasMessageContaining("No extractable text")
				.extracting(ex -> ((InvalidResumeException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void rejectsPasswordProtectedPdf() throws IOException {
		byte[] encryptedPdf = createEncryptedPdf("Secret Resume Text");
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"protected.pdf",
				"application/pdf",
				encryptedPdf
		);

		assertThatThrownBy(() -> service.extractText(file))
				.isInstanceOf(InvalidResumeException.class)
				.hasMessageContaining("Password-protected")
				.extracting(ex -> ((InvalidResumeException) ex).getStatus())
				.isEqualTo(HttpStatus.BAD_REQUEST);
	}

	@Test
	void rejectsFileExceedingSizeLimit() throws IOException {
		ResumeTextExtractionService strictService = new ResumeTextExtractionService(100);
		byte[] pdfBytes = createPdfWithText("Resume content larger than 100 bytes");
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"large_resume.pdf",
				"application/pdf",
				pdfBytes
		);

		assertThatThrownBy(() -> strictService.extractText(file))
				.isInstanceOf(InvalidResumeException.class)
				.hasMessageContaining("exceeds the maximum allowed limit")
				.extracting(ex -> ((InvalidResumeException) ex).getStatus().value())
				.isEqualTo(413);
	}

	private byte[] createPdfWithText(String... pageTexts) throws IOException {
		try (PDDocument document = new PDDocument();
				ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
			for (String text : pageTexts) {
				PDPage page = new PDPage();
				document.addPage(page);
				try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
					stream.beginText();
					stream.setFont(font, 12);
					stream.newLineAtOffset(72, 700);
					stream.showText(text);
					stream.endText();
				}
			}
			document.save(output);
			return output.toByteArray();
		}
	}

	private byte[] createBlankPdf() throws IOException {
		try (PDDocument document = new PDDocument();
				ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			document.addPage(new PDPage());
			document.save(output);
			return output.toByteArray();
		}
	}

	private byte[] createEncryptedPdf(String text) throws IOException {
		try (PDDocument document = new PDDocument();
				ByteArrayOutputStream output = new ByteArrayOutputStream()) {
			PDPage page = new PDPage();
			document.addPage(page);
			try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
				stream.beginText();
				stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
				stream.newLineAtOffset(72, 700);
				stream.showText(text);
				stream.endText();
			}
			StandardProtectionPolicy policy = new StandardProtectionPolicy("owner123", "user123", new AccessPermission());
			policy.setEncryptionKeyLength(128);
			document.protect(policy);
			document.save(output);
			return output.toByteArray();
		}
	}
}
