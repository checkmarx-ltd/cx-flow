package com.checkmarx.flow.service;

import com.checkmarx.flow.config.FlowProperties;
import com.checkmarx.flow.custom.PDFProperties;
import com.checkmarx.flow.dto.BugTracker;
import com.checkmarx.flow.dto.ScanRequest;
import com.checkmarx.flow.exception.ExitThrowable;
import com.checkmarx.flow.exception.MachinaRuntimeException;
import com.checkmarx.sdk.config.CxProperties;
import com.checkmarx.sdk.config.PDFPropertiesSCA;
import com.checkmarx.sdk.config.ScaProperties;
import com.checkmarx.sdk.dto.ast.ScanParams;
import com.checkmarx.sdk.service.scanner.AbstractScanner;
import com.checkmarx.sdk.service.scanner.ScaScanner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SCAScannerPdfTest {

    @TempDir
    Path tempDir;

    private AbstractScanner client;
    private SCAScanner scanner;
    private ScanRequest request;

    @BeforeEach
    void setUp() {
        client = mock(AbstractScanner.class);
        BugTrackerEventTrigger trigger = mock(BugTrackerEventTrigger.class);
        when(trigger.triggerScanStartedEvent(any())).thenReturn(BugTracker.Type.CUSTOM);
        PDFProperties pdf = new PDFProperties();
        pdf.setFileNameFormat("repro.pdf");
        pdf.setDataFolder(tempDir.toString());
        scanner = new SCAScanner(mock(ScaScanner.class), new FlowProperties(), trigger, new ScaProperties(),
                mock(ResultsService.class), pdf, new CxProperties(), trigger, client, mock(ProjectNameGenerator.class));
        request = new ScanRequest();
        request.setProject("repro");
        request.setRepoType(ScanRequest.Repository.NA);
        request.setBugTracker(BugTracker.builder().type(BugTracker.Type.CUSTOM).customBean("pdf").build());
    }

    @Test
    void scanFailureInPdfModeExitsWithBuildInterrupted() {
        doThrow(new RuntimeException("invalid_grant")).when(client).scanForPDF(any(ScanParams.class), any(PDFPropertiesSCA.class));

        MachinaRuntimeException ex = assertThrows(MachinaRuntimeException.class,
                () -> scanner.scanCliToGeneratePDF(request, "cxFullScan", new File(".")));

        ExitThrowable cause = assertInstanceOf(ExitThrowable.class, ex.getCause());
        assertEquals(10, cause.getExitCode());
    }

    @Test
    void scanSuccessInPdfModeDoesNotThrow() {
        assertDoesNotThrow(() -> scanner.scanCliToGeneratePDF(request, "cxFullScan", new File(".")));
        verify(client).scanForPDF(any(ScanParams.class), any(PDFPropertiesSCA.class));
    }

    @Test
    void sdkErrorAfterPdfWasWrittenIsNotAFailure() {
        doAnswer(inv -> {
            Files.writeString(tempDir.resolve("SCA_repro.pdf"), "%PDF-1.4");
            throw new RuntimeException("Unable to get scan results: scan not found.");
        }).when(client).scanForPDF(any(ScanParams.class), any(PDFPropertiesSCA.class));

        assertDoesNotThrow(() -> scanner.scanCliToGeneratePDF(request, "cxFullScan", new File(".")));
    }

    @Test
    void otherSdkErrorIsAFailureEvenIfAPdfExists() {
        doAnswer(inv -> {
            Files.writeString(tempDir.resolve("SCA_repro.pdf"), "%PDF-1.4");
            throw new RuntimeException("connection reset while downloading report");
        }).when(client).scanForPDF(any(ScanParams.class), any(PDFPropertiesSCA.class));

        MachinaRuntimeException ex = assertThrows(MachinaRuntimeException.class,
                () -> scanner.scanCliToGeneratePDF(request, "cxFullScan", new File(".")));

        assertEquals(10, assertInstanceOf(ExitThrowable.class, ex.getCause()).getExitCode());
    }

    @Test
    void scanNotFoundWithoutAValidPdfHeaderIsAFailure() {
        doAnswer(inv -> {
            Files.writeString(tempDir.resolve("SCA_repro.pdf"), "truncated");
            throw new RuntimeException("Unable to get scan results: scan not found.");
        }).when(client).scanForPDF(any(ScanParams.class), any(PDFPropertiesSCA.class));

        assertThrows(MachinaRuntimeException.class,
                () -> scanner.scanCliToGeneratePDF(request, "cxFullScan", new File(".")));
    }

    @Test
    void noneTrackerFailureAlsoExitsWithBuildInterrupted() {
        BugTrackerEventTrigger trigger = mock(BugTrackerEventTrigger.class);
        when(trigger.triggerScanStartedEvent(any())).thenReturn(BugTracker.Type.NONE);
        PDFProperties pdf = new PDFProperties();
        pdf.setFileNameFormat("repro.pdf");
        pdf.setDataFolder(tempDir.toString());
        SCAScanner noneScanner = new SCAScanner(mock(ScaScanner.class), new FlowProperties(), trigger, new ScaProperties(),
                mock(ResultsService.class), pdf, new CxProperties(), trigger, client, mock(ProjectNameGenerator.class));
        doThrow(new RuntimeException("boom")).when(client).scanWithNoWaitingToResults(any(ScanParams.class));

        MachinaRuntimeException ex = assertThrows(MachinaRuntimeException.class,
                () -> noneScanner.scanCliToGeneratePDF(request, "cxFullScan", new File(".")));

        assertEquals(10, assertInstanceOf(ExitThrowable.class, ex.getCause()).getExitCode());
    }
}
