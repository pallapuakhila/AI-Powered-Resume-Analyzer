package com.resumeanalyzer.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.resumeanalyzer.config.CorsConfig;
import com.resumeanalyzer.exception.GlobalExceptionHandler;
import com.resumeanalyzer.service.ResumeTextExtractionService;

@WebMvcTest(ResumeController.class)
@Import({CorsConfig.class, GlobalExceptionHandler.class, ResumeTextExtractionService.class})
class ResumeControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void uploadValidPdfReturnsStructuredJsonAndCorsHeader() throws Exception {
		byte[] pdfBytes = createPdf("Alex Kumar - Software Engineer | Java, Spring Boot, SQL");
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"alex_resume.pdf",
				"application/pdf",
				pdfBytes
		);

		mockMvc.perform(multipart("/api/resumes/extract")
						.file(file)
						.header("Origin", "http://localhost:5173"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
				.andExpect(jsonPath("$.fileName").value("alex_resume.pdf"))
				.andExpect(jsonPath("$.fileSizeBytes").value(pdfBytes.length))
				.andExpect(jsonPath("$.pageCount").value(1))
				.andExpect(jsonPath("$.extractedText", containsString("Alex Kumar - Software Engineer")))
				.andExpect(jsonPath("$.characterCount").isNumber());
	}

	@Test
	void uploadMissingFilePartReturnsBadRequest() throws Exception {
		mockMvc.perform(multipart("/api/resumes/extract"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.error").value("Bad Request"))
				.andExpect(jsonPath("$.message", containsString("Missing required file part")))
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void uploadEmptyFileReturnsBadRequest() throws Exception {
		MockMultipartFile emptyFile = new MockMultipartFile(
				"file",
				"empty.pdf",
				"application/pdf",
				new byte[0]
		);

		mockMvc.perform(multipart("/api/resumes/extract").file(emptyFile))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("empty")));
	}

	@Test
	void uploadNonPdfReturnsUnsupportedMediaType() throws Exception {
		MockMultipartFile txtFile = new MockMultipartFile(
				"file",
				"resume.txt",
				"text/plain",
				"Hello world".getBytes(StandardCharsets.UTF_8)
		);

		mockMvc.perform(multipart("/api/resumes/extract").file(txtFile))
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.status").value(415))
				.andExpect(jsonPath("$.message", containsString("Only PDF files")));
	}

	@Test
	void uploadBlankPdfReturnsBadRequest() throws Exception {
		byte[] blankPdf = createBlankPdf();
		MockMultipartFile file = new MockMultipartFile(
				"file",
				"blank.pdf",
				"application/pdf",
				blankPdf
		);

		mockMvc.perform(multipart("/api/resumes/extract").file(file))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("No extractable text")));
	}

	@Test
	void uploadCorruptedPdfReturnsBadRequest() throws Exception {
		MockMultipartFile corrupted = new MockMultipartFile(
				"file",
				"broken.pdf",
				"application/pdf",
				"%PDF-1.7\nbroken data".getBytes(StandardCharsets.US_ASCII)
		);

		mockMvc.perform(multipart("/api/resumes/extract").file(corrupted))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.message", containsString("Invalid or corrupted PDF")));
	}

	private byte[] createPdf(String text) throws IOException {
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
}
