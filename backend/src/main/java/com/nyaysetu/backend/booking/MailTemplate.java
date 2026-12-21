package com.nyaysetu.backend.booking;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import static org.springframework.web.util.HtmlUtils.htmlEscape;

record MailTemplate(String subject, String html) {
    private static String safe(String s) { return s == null ? "" : htmlEscape(s); }
    private static String button(String link, String text) {
        return "<a style=\"display:inline-block;padding:14px 22px;background:#fe7f2d;color:#151922;"
                +"border-radius:8px;font-weight:bold;text-decoration:none\" href=\""+safe(link)+"\">"+text+"</a>";
    }

    static MailTemplate render(Booking b, MailEvent.Kind kind, String site, boolean preview) {
        String heading = switch (kind) {
            case CONFIRMED -> "Booking and payment confirmed";
            case NEW_REQUEST -> "New paid consultation request";
            case ACCEPTED -> "Your advocate accepted your request";
            case SCHEDULED -> "Your Legal Consultation Has Been Scheduled";
            case RESCHEDULED -> "Your meeting time or details have changed";
            case REMINDER_24H -> "Consultation reminder for tomorrow";
            case REMINDER_1H -> "Your consultation starts within the hour";
            case REJECTED -> "Your consultation request was declined";
            case CANCELLED, ADVOCATE_CANCELLED -> "Consultation cancelled";
            case REFUNDED -> "Your consultation refund was processed";
            case COMPLETED -> "Consultation completed";
        };
        String amount = String.format(Locale.ROOT,"INR %.2f",b.amount/100.0);
        String text = switch (kind) {
            case CONFIRMED -> "Razorpay verified your test payment of "+amount+" ("+safe(b.paymentId)
                    +"). No real funds were transferred. Your request was submitted to "+safe(b.advocate)
                    +". You can download your receipt in your account.";
            case NEW_REQUEST -> "A client selected you for a consultation. Payment was verified. Sign in to review the request and documents.";
            case ACCEPTED -> safe(b.advocate)+" accepted your consultation. No further payment is required. Meeting details are sent separately.";
            case SCHEDULED, RESCHEDULED, REMINDER_24H, REMINDER_1H -> meeting(b);
            case REJECTED, CANCELLED -> "Reason: "+safe(b.reason)+"<br>A refund review has been opened. Check your dashboard for updates.";
            case ADVOCATE_CANCELLED -> "The client cancelled this consultation. Any previous meeting invitation is no longer valid.";
            case REFUNDED -> "Razorpay processed the test refund of "+amount+". Refund reference "+safe(b.refundId)+".";
            case COMPLETED -> "Thank you for meeting with "+safe(b.advocate)+". Please share your feedback on this booking in your account.";
        };
        String target = site + (kind.advocate() ? "/lawyer/consultations" : "/consultations") + "#booking-" + b.id;
        String link = button(target, kind == MailEvent.Kind.COMPLETED ? "Give feedback" : "View booking securely");
        String html = """
                <!doctype html><html lang="en"><body style="margin:0;background:#f4f1ea;font:16px/1.6 Arial,sans-serif;color:#192031">
                <div style="max-width:600px;margin:24px auto;background:white;border-radius:12px;overflow:hidden">
                <div style="background:#141927;color:#ffbd78;padding:20px;font:bold 24px Georgia,serif">
                %s NyayaSetu</div>
                <div style="padding:24px">%s<h2>%s</h2>Dear %s,<p>%s</p>
                <p>Booking ID: %s</p>%s<p>For privacy, sign in to access documents.</p>
                <p>Regards,<br>Team NyayaSetu</p></div></div></body></html>
                """.formatted(site.isBlank() ? "" : "<img width=\"44\" height=\"44\" style=\"vertical-align:middle\" src=\""
                +safe(site)+"/logo-poster.png\" alt=\"\">",preview ? "<b>Sample only. No booking or transaction was created.</b>" : "",
                heading,safe(kind.advocate() ? b.advocate : b.name),text,safe(b.id),preview || site.isBlank() ? "" : link);
        return new MailTemplate((preview ? "[Preview] " : "") + heading + " \u2013 NyayaSetu",html);
    }

    private static String meeting(Booking b) {
        String specialization = b.specialization == null || b.specialization.isBlank() ? "Not specified" : safe(b.specialization);
        return """
                Please use the latest meeting details below.<br><br>
                Advocate: %s<br>Specialization: %s<br>Meeting date: %s<br>Meeting time: %s IST<br>
                Duration: %d minutes<br>Google Meet link: %s<br>%s<br><br>%s
                """.formatted(safe(b.advocate),specialization,b.scheduledAt.toLocalDate(),
                b.scheduledAt.format(DateTimeFormatter.ofPattern("hh:mm a",Locale.ENGLISH)),
                b.minutes,safe(b.meeting),safe(b.instructions),button(b.meeting,"JOIN MEETING"));
    }
}
