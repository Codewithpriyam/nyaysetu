package com.nyaysetu.backend.booking;

import tools.jackson.databind.ObjectMapper;
import com.nyaysetu.backend.model.User;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.IOException;
import java.util.*;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1")
public class BookingController {
    private final ReceiptPdfService receiptPdfService;
    private final BookingService service;
    private final BookingMail mail;
    private final ObjectMapper json;
    private final BookingGateway gateway;
    private final jakarta.persistence.EntityManager db;

    public BookingController(BookingMail mail, BookingService service, ObjectMapper json, BookingGateway gateway, jakarta.persistence.EntityManager db,
                             ReceiptPdfService receiptPdfService) {
        this.receiptPdfService = receiptPdfService;
        this.mail = mail;
        this.gateway = gateway;
        this.db = db;
        this.service = service;
        this.json = json;
    }


    @GetMapping("/bookings")
    public List<Booking> list(@AuthenticationPrincipal User user) { return service.list(user); }

    @PreAuthorize("hasRole('USER')")
    @PostMapping("/bookings")
    public Booking draft(@AuthenticationPrincipal User user, @RequestPart BookingService.Details details,
                         @RequestPart(required=false) List<MultipartFile> files) {
        return service.draft(user,details,files==null?List.of():files);
    }

    @PreAuthorize("hasRole('USER')")
    @PostMapping("/bookings/{id}/order")
    public Map<String,Object> order(@AuthenticationPrincipal User user,@PathVariable String id) {
        return service.order(user,id);
    }

    record Confirmation(String razorpay_payment_id,String razorpay_signature) {}

    @PreAuthorize("hasRole('USER')")
    @PostMapping("/bookings/{id}/confirm")
    public void confirm(@AuthenticationPrincipal User user,@PathVariable String id,@RequestBody Confirmation body) {
        service.confirm(user,id,body.razorpay_payment_id,body.razorpay_signature);
    }

    @PostMapping("/payments/razorpay/webhook")
    public void webhook(@RequestHeader(value="X-Razorpay-Signature",required=false) String signature,
                        @RequestBody(required=false) byte[] raw) {
        if (raw==null) throw new ResponseStatusException(UNAUTHORIZED);
        gateway.authenticate(raw,signature);
        service.event(json.readTree(raw));
    }

    @PostMapping("/lawyer/bookings/{id}/accept")
    public void accept(@AuthenticationPrincipal User user,@PathVariable String id) { service.decide(user,id,true,null); }

    record Message(String text) {}

    @PostMapping("/lawyer/bookings/{id}/reject")
    public void reject(@AuthenticationPrincipal User user,@PathVariable String id,@RequestBody Message body) {
        service.decide(user,id,false,body.text);
    }

    @PostMapping("/lawyer/bookings/{id}/schedule")
    public void schedule(@AuthenticationPrincipal User user,@PathVariable String id,@RequestBody BookingService.Schedule body) {
        service.schedule(user,id,body,false);
    }

    @PostMapping("/lawyer/bookings/{id}/reschedule")
    public void reschedule(@AuthenticationPrincipal User user,@PathVariable String id,@RequestBody BookingService.Schedule body) {
        service.schedule(user,id,body,true);
    }

    @PreAuthorize("hasAnyRole('USER','LAWYER')")
    @PostMapping({"/bookings/{id}/cancel","/lawyer/bookings/{id}/cancel"})
    public void cancel(@AuthenticationPrincipal User user,@PathVariable String id,@RequestBody Message body) {
        service.cancel(user,id,body.text);
    }

    @Transactional
    @PreAuthorize("hasRole('USER')")
    @PostMapping("/bookings/{id}/feedback")
    public void feedback(@AuthenticationPrincipal User user,@PathVariable String id,@RequestBody Message body) {
        var b = service.owned(user,id);
        BookingService.expect(b,"COMPLETED");
        if (b.feedback != null) throw new ResponseStatusException(CONFLICT);
        b.feedback = BookingService.required(body.text,1500);
    }

    @PostMapping("/lawyer/bookings/{id}/complete")
    public void complete(@AuthenticationPrincipal User user,@PathVariable String id) { service.complete(user,id); }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/admin/bookings/email-preview")
    public Map<String,String> preview(@AuthenticationPrincipal User user, @RequestParam boolean declined) {
        return Map.of("status",mail.preview(user.getEmail(), declined));
    }

    @PostMapping("/admin/bookings/{id}/refund")
    public void refund(@AuthenticationPrincipal User user,@PathVariable String id) { service.refund(user,id); }

    @Transactional
    @GetMapping("/admin/bookings/{id}/emails")
    public List<BookingMail.Entry> history(@AuthenticationPrincipal User user,@PathVariable String id) {
        return mail.history(service.owned(user,id));
    }

    @Transactional
    @PostMapping("/admin/bookings/{id}/emails/{event}/retry")
    public void retry(@AuthenticationPrincipal User user,@PathVariable String id,@PathVariable String event) {
        mail.retry(service.owned(user,id),event);
    }

    @Transactional
    @PreAuthorize("hasRole('USER')")
    @PostMapping("/bookings/{id}/complaint")
    public void complain(@AuthenticationPrincipal User user,@PathVariable String id,@RequestBody Message body) {
        var b = service.owned(user,id);
        if (b.paidAt==null || b.complaint!=null) throw new ResponseStatusException(CONFLICT);
        b.complaint = BookingService.required(body.text,1500);
    }

    @Transactional
    @PostMapping("/admin/bookings/{id}/resolve")
    public void resolve(@AuthenticationPrincipal User user,@PathVariable String id,@RequestBody Message body) {
        var b = service.owned(user,id);
        if (b.complaint==null || b.resolution!=null) throw new ResponseStatusException(CONFLICT);
        b.resolution = BookingService.required(body.text,1500);
    }

    @GetMapping("/admin/bookings/commission")
    public int commission() { return service.commission(); }

    @PutMapping("/admin/bookings/commission")
    public void change(@RequestParam int basisPoints) { service.commission(basisPoints); }

    @Transactional
    @GetMapping("/bookings/{id}/files/{file}")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal User user,@PathVariable String id,@PathVariable String file) {
        var b = service.owned(user,id);
        if (!b.files.containsKey(file)) throw new ResponseStatusException(NOT_FOUND);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header("Content-Disposition",ContentDisposition.attachment()
                        .filename(b.files.get(file),java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .body(db.find(BookingContent.class,file).bytes);
    }

    @Transactional
    @GetMapping("/bookings/{id}/receipt")
    public ResponseEntity<byte[]> receipt(@AuthenticationPrincipal User user, @PathVariable String id) {
        var b = service.owned(user,id);
        if (b.paidAt==null) throw new ResponseStatusException(NOT_FOUND);

        byte[] pdf;
        try {
            pdf = receiptPdfService.generateReceipt(b);
        } catch (IOException | RuntimeException ex) {
            return ResponseEntity.internalServerError().cacheControl(CacheControl.noStore()).build();
        }
        var attachment = ContentDisposition.attachment()
                .filename("NyayaSetu_Receipt_" + b.id + ".pdf").build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment.toString())
                .body(pdf);
    }
}
