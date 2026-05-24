package com.devtools.tfdiag.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.tfdiag.TfDiagException;
import com.devtools.tfdiag.TfDiagService;

public class TfDiagServiceCoreTest {

    private final TfDiagService service = new TfDiagService();

    @Test
    public void testResourceChainImplicitDependencies() {
        String hcl = """
            resource "aws_vpc" "main" {
              cidr_block = "10.0.0.0/16"
            }

            resource "aws_subnet" "private" {
              vpc_id            = aws_vpc.main.id
              cidr_block        = "10.0.1.0/24"
              availability_zone = "us-east-1a"
            }

            resource "aws_instance" "web" {
              ami           = "ami-12345"
              instance_type = "t2.micro"
              subnet_id     = aws_subnet.private.id
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "test-001", hcl, false, false, true, null);

        assertEquals(3, result.resourceCount());
        assertEquals(0, result.moduleCount());
        assertEquals(2, result.edgeCount());
        assertFalse(result.hasCycle());
        assertFalse(result.hasUnresolved());

        assertNotNull(result.dotGraph());
        assertTrue(result.dotGraph().contains("aws_vpc.main"));
        assertTrue(result.dotGraph().contains("aws_subnet.private"));
        assertTrue(result.dotGraph().contains("aws_instance.web"));

        assertEquals(2, result.edges().size());
        assertEquals("aws_instance.web", result.edges().get(0).from());
        assertEquals("aws_subnet.private", result.edges().get(0).to());
        assertEquals("aws_subnet.private", result.edges().get(1).from());
        assertEquals("aws_vpc.main", result.edges().get(1).to());
    }

    @Test
    public void testModuleReferenceAndNestedResources() {
        String hcl = """
            module "network" {
              source = "./modules/network"
              vpc_cidr = "10.0.0.0/16"
            }

            resource "aws_security_group" "web" {
              name        = "web-sg"
              vpc_id      = module.network.vpc_id
            }

            module "app" {
              source = "./modules/app"
              subnet_ids = module.network.private_subnets
              depends_on = [module.network]
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "test-002", hcl, false, false, false, null);

        assertEquals(1, result.resourceCount());
        assertEquals(2, result.moduleCount());
        assertFalse(result.hasCycle());

        boolean hasModuleEdge = result.edges().stream()
                .anyMatch(e -> "module.app".equals(e.from()) && "module.network".equals(e.to()));
        assertTrue(hasModuleEdge);
    }

    @Test
    public void testExplicitDependsOnCycleDetection() {
        String hcl = """
            resource "aws_security_group" "a" {
              name = "sg-a"
              depends_on = [aws_security_group.b]
            }

            resource "aws_security_group" "b" {
              name = "sg-b"
              depends_on = [aws_security_group.a]
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "test-003", hcl, false, false, false, null);

        assertTrue(result.hasCycle());
        assertEquals(1, result.cycleWitnesses().size());

        List<String> cycle = result.cycleWitnesses().get(0).cycle();
        assertEquals("aws_security_group.a", cycle.get(0));
        assertEquals("aws_security_group.b", cycle.get(1));
        assertEquals("aws_security_group.a", cycle.get(2));
    }

    @Test
    public void testFailOnCycleThrowsException() {
        String hcl = """
            resource "aws_sns_topic" "a" {
              name = "topic-a"
              depends_on = [aws_sns_topic.b]
            }

            resource "aws_sns_topic" "b" {
              name = "topic-b"
              depends_on = [aws_sns_topic.a]
            }
            """;

        TfDiagException ex = assertThrows(TfDiagException.class, () -> {
            service.analyze("test-004", hcl, true, false, false, null);
        });

        assertEquals(TfDiagException.ErrorCode.CYCLE_DETECTED, ex.getErrorCode());
    }

    @Test
    public void testUnresolvedReferenceDetection() {
        String hcl = """
            resource "aws_instance" "web" {
              ami           = "ami-12345"
              instance_type = "t2.micro"
              subnet_id     = aws_subnet.nonexistent.id
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "test-005", hcl, false, false, false, null);

        assertTrue(result.hasUnresolved());
        assertEquals(1, result.unresolvedReferences().size());
        assertEquals("aws_subnet.nonexistent.id", result.unresolvedReferences().get(0).reference());
        assertEquals("aws_instance.web", result.unresolvedReferences().get(0).fromAddress());
    }

    @Test
    public void testFailOnUnresolvedThrowsException() {
        String hcl = """
            resource "aws_instance" "web" {
              subnet_id = aws_subnet.missing.id
            }
            """;

        TfDiagException ex = assertThrows(TfDiagException.class, () -> {
            service.analyze("test-006", hcl, false, true, false, null);
        });

        assertEquals(TfDiagException.ErrorCode.UNRESOLVED_REFERENCE, ex.getErrorCode());
    }

    @Test
    public void testDataSourceParsing() {
        String hcl = """
            data "aws_ami" "ubuntu" {
              most_recent = true
              owners      = ["amazon"]
            }

            resource "aws_instance" "web" {
              ami           = data.aws_ami.ubuntu.id
              instance_type = "t2.micro"
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "test-007", hcl, false, false, false, null);

        assertEquals(2, result.resourceCount());
        assertEquals(1, result.edgeCount());
        assertEquals("aws_instance.web", result.edges().get(0).from());
        assertEquals("data.aws_ami.ubuntu", result.edges().get(0).to());
    }

    @Test
    public void testEmptyHclContent() {
        TfDiagService.AnalysisResult result = service.analyze(
                "test-008", "", false, false, false, null);

        assertEquals(0, result.resourceCount());
        assertEquals(0, result.moduleCount());
        assertEquals(0, result.edgeCount());
        assertFalse(result.hasCycle());
        assertFalse(result.hasUnresolved());
        assertTrue(result.success());
    }

    @Test
    public void testNullHclThrowsException() {
        TfDiagException ex = assertThrows(TfDiagException.class, () -> {
            service.analyze("test-009", null, false, false, false, null);
        });

        assertEquals(TfDiagException.ErrorCode.INVALID_FORMAT, ex.getErrorCode());
    }

    @Test
    public void testBatchAnalysisWithMixedResults() {
        String validHcl = "resource \"aws_s3_bucket\" \"data\" { bucket = \"my-bucket\" }";
        String invalidHcl = "resource \"aws_instance\" \"web\" { subnet_id = aws_subnet.missing.id }";

        List<com.devtools.tfdiag.TfDiagApiRequest> items = new ArrayList<>();
        items.add(new com.devtools.tfdiag.TfDiagApiRequest(
                "batch-001", validHcl, false, true, false, null));
        items.add(null);
        items.add(new com.devtools.tfdiag.TfDiagApiRequest(
                "batch-003", invalidHcl, false, true, false, null));
        items.add(new com.devtools.tfdiag.TfDiagApiRequest(
                "batch-004", validHcl, false, false, false, null));

        TfDiagService.BatchResult batchResult = service.analyzeBatch(items);

        assertEquals(4, batchResult.results().size());
        assertNotNull(batchResult.results().get(0));
        assertNull(batchResult.results().get(1));
        assertNull(batchResult.results().get(2));
        assertNotNull(batchResult.results().get(3));

        assertEquals(2, batchResult.partialFailures().size());
        assertEquals(1, batchResult.partialFailures().get(0).index());
        assertEquals(2, batchResult.partialFailures().get(1).index());
    }

    @Test
    public void testBatchNullThrowsException() {
        TfDiagException ex = assertThrows(TfDiagException.class, () -> {
            service.analyzeBatch(null);
        });

        assertEquals(TfDiagException.ErrorCode.INVALID_FORMAT, ex.getErrorCode());
    }
}
