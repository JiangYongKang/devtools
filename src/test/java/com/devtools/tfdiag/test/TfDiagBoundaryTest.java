package com.devtools.tfdiag.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.tfdiag.TfDiagException;
import com.devtools.tfdiag.TfDiagLimits;
import com.devtools.tfdiag.TfDiagService;

public class TfDiagBoundaryTest {

    private final TfDiagService service = new TfDiagService();

    @Test
    public void testModuleDepthBoundary() {
        StringBuilder hcl = new StringBuilder();
        for (int i = 0; i < TfDiagLimits.MAX_MODULE_DEPTH + 2; i++) {
            hcl.append("module \"layer").append(i).append("\" {\n");
            hcl.append("  source = \"./module\"\n");
        }
        for (int i = 0; i < TfDiagLimits.MAX_MODULE_DEPTH + 2; i++) {
            hcl.append("}\n");
        }

        TfDiagService.AnalysisResult result = service.analyze(
                "boundary-001", hcl.toString(), false, false, false, null);

        assertTrue(result.parseFailures().size() >= 1);
        boolean hasDepthExceeded = result.parseFailures().stream()
                .anyMatch(f -> "module depth exceeded".equals(f.errorMessage()));
        assertTrue(hasDepthExceeded);
    }

    @Test
    public void testBatchSizeExceeded() {
        List<com.devtools.tfdiag.TfDiagApiRequest> items = new ArrayList<>();
        for (int i = 0; i < TfDiagLimits.MAX_BATCH_FILES + 1; i++) {
            items.add(new com.devtools.tfdiag.TfDiagApiRequest(
                    "batch-" + i, "resource \"aws_s3_bucket\" \"b" + i + "\" { }",
                    false, false, false, null));
        }

        TfDiagException ex = assertThrows(TfDiagException.class, () -> {
            service.analyzeBatch(items);
        });

        assertEquals(TfDiagException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    public void testFileSizeExceeded() {
        StringBuilder largeHcl = new StringBuilder();
        while (largeHcl.toString().getBytes().length <= TfDiagLimits.MAX_FILE_BYTES) {
            largeHcl.append("# comment line to increase file size xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx\n");
        }

        TfDiagException ex = assertThrows(TfDiagException.class, () -> {
            service.analyze("boundary-002", largeHcl.toString(), false, false, false, null);
        });

        assertEquals(TfDiagException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    public void testProviderBlockHeredocIgnored() {
        String hcl = """
            provider "aws" {
              region = "us-east-1"
              assume_role {
                role_arn = <<EOF
            arn:aws:iam::123456789012:role/MyRole
            aws_s3_bucket.data.id
            EOF
              }
            }

            resource "aws_s3_bucket" "data" {
              bucket = "my-bucket"
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "boundary-003", hcl, false, false, false, null);

        assertEquals(1, result.resourceCount());
        assertEquals(0, result.edgeCount());
        assertFalse(result.hasUnresolved());
    }

    @Test
    public void testModuleOutputReferencePlaceholder() {
        String hcl = """
            module "network" {
              source = "./modules/network"
            }

            resource "aws_instance" "web" {
              ami           = "ami-12345"
              instance_type = "t2.micro"
              subnet_id     = module.network.private_subnet_id
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "boundary-004", hcl, false, false, false, null);

        assertEquals(1, result.resourceCount());
        assertEquals(1, result.moduleCount());
        assertEquals(1, result.edgeCount());
        assertEquals("aws_instance.web", result.edges().get(0).from());
        assertEquals("module.network", result.edges().get(0).to());
    }

    @Test
    public void testDeterministicOrdering() {
        String hcl1 = """
            resource "aws_zebra" "z" { }
            resource "aws_alpha" "a" { }
            resource "aws_beta" "b" { depends_on = [aws_alpha.a] }
            resource "aws_delta" "d" { depends_on = [aws_beta.b, aws_alpha.a] }
            """;

        String hcl2 = """
            resource "aws_delta" "d" { depends_on = [aws_beta.b, aws_alpha.a] }
            resource "aws_beta" "b" { depends_on = [aws_alpha.a] }
            resource "aws_alpha" "a" { }
            resource "aws_zebra" "z" { }
            """;

        TfDiagService.AnalysisResult result1 = service.analyze(
                "order-001", hcl1, false, false, false, null);
        TfDiagService.AnalysisResult result2 = service.analyze(
                "order-002", hcl2, false, false, false, null);

        assertEquals(result1.edges().size(), result2.edges().size());
        for (int i = 0; i < result1.edges().size(); i++) {
            assertEquals(result1.edges().get(i).from(), result2.edges().get(i).from());
            assertEquals(result1.edges().get(i).to(), result2.edges().get(i).to());
        }
    }

    @Test
    public void testEmptyModuleBlock() {
        String hcl = """
            module "empty" {
              source = "./empty"
            }

            module "with_ref" {
              source = "./ref"
              input = module.empty.output
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "boundary-005", hcl, false, false, false, null);

        assertEquals(2, result.moduleCount());
        assertEquals(1, result.edgeCount());
        assertEquals("module.with_ref", result.edges().get(0).from());
        assertEquals("module.empty", result.edges().get(0).to());
    }

    @Test
    public void testMixedExplicitImplicitDependencies() {
        String hcl = """
            resource "aws_vpc" "main" { }

            resource "aws_subnet" "public" {
              vpc_id = aws_vpc.main.id
            }

            resource "aws_security_group" "web" {
              vpc_id = aws_vpc.main.id
              depends_on = [aws_subnet.public]
            }

            resource "aws_instance" "app" {
              subnet_id     = aws_subnet.public.id
              vpc_security_group_ids = [aws_security_group.web.id]
              depends_on = [aws_vpc.main]
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "boundary-006", hcl, false, false, false, null);

        assertEquals(4, result.resourceCount());
        assertTrue(result.edgeCount() >= 4);
        assertFalse(result.hasCycle());
    }

    @Test
    public void testThreeNodeCycle() {
        String hcl = """
            resource "aws_sns_topic" "a" {
              depends_on = [aws_sns_topic.b]
            }
            resource "aws_sns_topic" "b" {
              depends_on = [aws_sns_topic.c]
            }
            resource "aws_sns_topic" "c" {
              depends_on = [aws_sns_topic.a]
            }
            """;

        TfDiagService.AnalysisResult result = service.analyze(
                "boundary-007", hcl, false, false, false, null);

        assertTrue(result.hasCycle());
        assertEquals(1, result.cycleWitnesses().size());
        assertEquals(4, result.cycleWitnesses().get(0).cycle().size());
    }

    @Test
    public void testSuccessFlagWithOnlyUnresolved() {
        String hcl = "resource \"aws_instance\" \"web\" { subnet_id = aws_subnet.missing.id }";

        TfDiagService.AnalysisResult result = service.analyze(
                "boundary-008", hcl, false, false, false, null);

        assertTrue(result.hasUnresolved());
        assertTrue(result.success());
    }
}
