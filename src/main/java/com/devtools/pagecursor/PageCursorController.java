package com.devtools.pagecursor;

import com.devtools.pagecursor.api.PageCursorApiErrorResponse;
import com.devtools.pagecursor.api.PageCursorApiRequest;
import com.devtools.pagecursor.api.PageCursorApiSuccessResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/pagecursor")
public class PageCursorController {

    private final PageCursorService pageCursorService;
    private final InMemoryPageDemoService demoService;

    public PageCursorController() {
        byte[] salt = new byte[]{0x73, 0x65, 0x63, 0x72, 0x65, 0x74, 0x2D, 0x73, 0x61, 0x6C, 0x74};
        this.pageCursorService = new PageCursorService(salt);

        List<InMemoryPageDemoService.DemoItem> demoData = List.of(
                new InMemoryPageDemoService.DemoItem(101, "alpha", 9500),
                new InMemoryPageDemoService.DemoItem(102, "beta", 9500),
                new InMemoryPageDemoService.DemoItem(103, "gamma", 9200),
                new InMemoryPageDemoService.DemoItem(104, "delta", 9000),
                new InMemoryPageDemoService.DemoItem(105, "epsilon", 8800),
                new InMemoryPageDemoService.DemoItem(106, "zeta", 8600),
                new InMemoryPageDemoService.DemoItem(107, "eta", 8500),
                new InMemoryPageDemoService.DemoItem(108, "theta", 8400),
                new InMemoryPageDemoService.DemoItem(109, "iota", 8300),
                new InMemoryPageDemoService.DemoItem(110, "kappa", 8200)
        );
        this.demoService = new InMemoryPageDemoService(pageCursorService, demoData);
    }

    @PostMapping("/demo/list")
    public ResponseEntity<?> list(@RequestBody PageCursorApiRequest apiRequest) {
        try {
            PageRequest request = new PageRequest(
                    apiRequest != null ? apiRequest.page() : null,
                    apiRequest != null ? apiRequest.size() : null,
                    apiRequest != null ? apiRequest.cursor() : null,
                    apiRequest != null ? apiRequest.includeTotal() : null
            );

            PageResult<InMemoryPageDemoService.DemoItem> result = demoService.fetchPage(request);
            return ResponseEntity.ok(PageCursorApiSuccessResponse.create(result));
        } catch (PageCursorException ex) {
            return ResponseEntity.badRequest()
                    .body(PageCursorApiErrorResponse.create(ex));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(PageCursorApiErrorResponse.create("INVALID_PARAMETER", ex.getMessage()));
        }
    }
}
