package mxmsg;

import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** pain.001.001.09 customer credit transfer initiation. Control sums are checked. */
public final class Pain001 {
    public static final String NS = "urn:iso:std:iso:20022:tech:xsd:pain.001.001.09";

    private Pain001() {}

    public record Credit(
            String endToEndId,
            Money amount,
            String creditorName,
            Pacs008.Address creditorAddress,
            String creditorIban,
            String creditorBic,
            String remittance) {
        public Credit {
            endToEndId = Rules.token(endToEndId, 35, "BAD_ID");
            if (amount == null || creditorAddress == null) {
                throw new MxException("BAD_XML", "missing credit");
            }
            creditorName = Rules.token(creditorName, 140, "BAD_ADDRESS");
            creditorIban = Iban.validate(creditorIban);
            creditorBic = creditorBic == null ? null : Rules.bic(creditorBic);
            remittance = Rules.optional(remittance, 140, "BAD_ID");
        }
    }

    public record Payment(
            String paymentId,
            String requestedDate,
            String debtorName,
            Pacs008.Address debtorAddress,
            String debtorIban,
            String debtorBic,
            List<Credit> credits) {
        public Payment {
            paymentId = Rules.token(paymentId, 35, "BAD_ID");
            requestedDate = Rules.date(requestedDate);
            debtorName = Rules.token(debtorName, 140, "BAD_ADDRESS");
            if (debtorAddress == null) {
                throw new MxException("BAD_ADDRESS", "debtor");
            }
            debtorIban = Iban.validate(debtorIban);
            debtorBic = Rules.bic(debtorBic);
            if (credits == null || credits.isEmpty() || credits.size() > 1000) {
                throw new MxException("BAD_COUNT", "credits");
            }
            if (credits.stream().anyMatch(credit -> credit == null)) {
                throw new MxException("BAD_COUNT", "null credit");
            }
            credits = List.copyOf(credits);
        }
    }

    public record Message(String msgId, String created, String initiator, List<Payment> payments) {
        public Message {
            msgId = Rules.token(msgId, 35, "BAD_ID");
            created = Rules.dateTime(created);
            initiator = Rules.token(initiator, 140, "BAD_ADDRESS");
            if (payments == null || payments.isEmpty() || payments.size() > 100) {
                throw new MxException("BAD_COUNT", "payments");
            }
            if (payments.stream().anyMatch(payment -> payment == null)) {
                throw new MxException("BAD_COUNT", "null payment");
            }
            String currency = null;
            int n = 0;
            for (Payment p : payments) {
                n += p.credits.size();
                for (Credit c : p.credits) {
                    if (currency == null) {
                        currency = c.amount.currency();
                    } else if (!currency.equals(c.amount.currency())) {
                        throw new MxException("BAD_MONEY", "mixed currencies");
                    }
                }
            }
            if (n > 1000) {
                throw new MxException("BAD_COUNT", "credits");
            }
            payments = List.copyOf(payments);
        }

        public Money controlSum() {
            Money sum = null;
            for (Payment p : payments) {
                for (Credit c : p.credits) {
                    sum = sum == null ? c.amount : sum.plus(c.amount);
                }
            }
            return sum;
        }
    }

    public static String write(Message m) {
        try {
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            Document doc = f.newDocumentBuilder().newDocument();
            Element root = doc.createElementNS(NS, "Document");
            root.setAttributeNS(javax.xml.XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "xmlns", NS);
            doc.appendChild(root);
            Element body = el(doc, "CstmrCdtTrfInitn");
            root.appendChild(body);
            Element hdr = el(doc, "GrpHdr");
            body.appendChild(hdr);
            text(doc, hdr, "MsgId", m.msgId);
            text(doc, hdr, "CreDtTm", m.created);
            int n = 0;
            for (Payment p : m.payments) {
                n += p.credits.size();
            }
            text(doc, hdr, "NbOfTxs", Integer.toString(n));
            text(doc, hdr, "CtrlSum", m.controlSum().format());
            Element init = el(doc, "InitgPty");
            hdr.appendChild(init);
            text(doc, init, "Nm", m.initiator);
            for (Payment p : m.payments) {
                body.appendChild(payment(doc, p));
            }
            return Xmls.emit(doc);
        } catch (MxException e) {
            throw e;
        } catch (Exception e) {
            throw new MxException("BAD_XML", "not writable");
        }
    }

    public static Message read(String xml) {
        Document doc = Xmls.parse(xml);
        Element root = doc.getDocumentElement();
        if (!"Document".equals(root.getLocalName()) || !NS.equals(root.getNamespaceURI())) {
            throw new MxException("BAD_XML", "root");
        }
        Element body = Xmls.need(root, NS, "CstmrCdtTrfInitn");
        Xmls.noExtras(root, NS, "CstmrCdtTrfInitn");
        Element hdr = Xmls.need(body, NS, "GrpHdr");
        String msgId = Xmls.leaf(Xmls.need(hdr, NS, "MsgId"));
        String created = Xmls.leaf(Xmls.need(hdr, NS, "CreDtTm"));
        String count = Xmls.leaf(Xmls.need(hdr, NS, "NbOfTxs"));
        String ctrl = Xmls.leaf(Xmls.need(hdr, NS, "CtrlSum"));
        String initiator = Xmls.leaf(Xmls.need(Xmls.need(hdr, NS, "InitgPty"), NS, "Nm"));
        Xmls.noExtras(Xmls.need(hdr, NS, "InitgPty"), NS, "Nm");
        Xmls.noExtras(hdr, NS, "MsgId", "CreDtTm", "NbOfTxs", "CtrlSum", "InitgPty");
        List<Element> pmts = children(body, "PmtInf");
        List<Payment> payments = new ArrayList<>();
        int n = 0;
        for (Element p : pmts) {
            Payment parsed = readPayment(p);
            n += parsed.credits.size();
            payments.add(parsed);
        }
        Xmls.noExtras(body, NS, "GrpHdr", "PmtInf");
        Message message = new Message(msgId, created, initiator, payments);
        if (!count.equals(Integer.toString(n))) {
            throw new MxException("BAD_COUNT", "NbOfTxs");
        }
        if (!ctrl.equals(message.controlSum().format())) {
            throw new MxException("BAD_SUM", "CtrlSum");
        }
        return message;
    }

    private static Payment readPayment(Element p) {
        String id = Xmls.leaf(Xmls.need(p, NS, "PmtInfId"));
        String method = Xmls.leaf(Xmls.need(p, NS, "PmtMtd"));
        if (!"TRF".equals(method)) {
            throw new MxException("BAD_XML", "PmtMtd");
        }
        String count = Xmls.leaf(Xmls.need(p, NS, "NbOfTxs"));
        String ctrl = Xmls.leaf(Xmls.need(p, NS, "CtrlSum"));
        Element when = Xmls.need(p, NS, "ReqdExctnDt");
        String date = Xmls.leaf(Xmls.need(when, NS, "Dt"));
        Xmls.noExtras(when, NS, "Dt");
        Element dbtr = Xmls.need(p, NS, "Dbtr");
        String name = Xmls.leaf(Xmls.need(dbtr, NS, "Nm"));
        Pacs008.Address address = address(Xmls.need(dbtr, NS, "PstlAdr"));
        Xmls.noExtras(dbtr, NS, "Nm", "PstlAdr");
        String iban = Xmls.leaf(Xmls.need(Xmls.need(Xmls.need(p, NS, "DbtrAcct"), NS, "Id"), NS, "IBAN"));
        String bic = Xmls.leaf(Xmls.need(Xmls.need(Xmls.need(p, NS, "DbtrAgt"), NS, "FinInstnId"), NS, "BICFI"));
        List<Credit> credits = new ArrayList<>();
        for (Element c : children(p, "CdtTrfTxInf")) {
            credits.add(readCredit(c));
        }
        if (!count.equals(Integer.toString(credits.size()))) {
            throw new MxException("BAD_COUNT", "payment NbOfTxs");
        }
        Payment payment = new Payment(id, date, name, address, iban, bic, credits);
        Money sum = null;
        for (Credit c : payment.credits) {
            sum = sum == null ? c.amount : sum.plus(c.amount);
        }
        if (sum == null || !ctrl.equals(sum.format())) {
            throw new MxException("BAD_SUM", "payment CtrlSum");
        }
        Xmls.noExtras(p, NS, "PmtInfId", "PmtMtd", "NbOfTxs", "CtrlSum", "ReqdExctnDt", "Dbtr", "DbtrAcct", "DbtrAgt", "CdtTrfTxInf");
        return payment;
    }

    private static Credit readCredit(Element c) {
        Element pmt = Xmls.need(c, NS, "PmtId");
        String e2e = Xmls.leaf(Xmls.need(pmt, NS, "EndToEndId"));
        Xmls.noExtras(pmt, NS, "EndToEndId");

        Element amount = Xmls.need(c, NS, "Amt");
        Element amt = Xmls.need(amount, NS, "InstdAmt");
        Money money = Money.parse(amt.getAttribute("Ccy"), Xmls.leaf(amt));
        Xmls.noExtras(amount, NS, "InstdAmt");

        String bic = null;
        Element agt = Xmls.child(c, NS, "CdtrAgt");
        if (agt != null) {
            Element fin = Xmls.need(agt, NS, "FinInstnId");
            bic = Xmls.leaf(Xmls.need(fin, NS, "BICFI"));
            Xmls.noExtras(fin, NS, "BICFI");
            Xmls.noExtras(agt, NS, "FinInstnId");
        }

        Element who = Xmls.need(c, NS, "Cdtr");
        String name = Xmls.leaf(Xmls.need(who, NS, "Nm"));
        Pacs008.Address address = address(Xmls.need(who, NS, "PstlAdr"));
        Xmls.noExtras(who, NS, "Nm", "PstlAdr");

        Element creditorAccount = Xmls.need(c, NS, "CdtrAcct");
        Element creditorAccountId = Xmls.need(creditorAccount, NS, "Id");
        String iban = Xmls.leaf(Xmls.need(creditorAccountId, NS, "IBAN"));
        Xmls.noExtras(creditorAccountId, NS, "IBAN");
        Xmls.noExtras(creditorAccount, NS, "Id");

        String rem = null;
        Element rmt = Xmls.child(c, NS, "RmtInf");
        if (rmt != null) {
            rem = Xmls.leaf(Xmls.need(rmt, NS, "Ustrd"));
            Xmls.noExtras(rmt, NS, "Ustrd");
        }
        Xmls.noExtras(c, NS, "PmtId", "Amt", "CdtrAgt", "Cdtr", "CdtrAcct", "RmtInf");
        return new Credit(e2e, money, name, address, iban, bic, rem);
    }

    private static Pacs008.Address address(Element e) {
        Xmls.noExtras(e, NS, "StrtNm", "BldgNb", "PstCd", "TwnNm", "Ctry", "AdrLine");
        List<String> lines = children(e, "AdrLine").stream().map(Xmls::leaf).toList();
        return new Pacs008.Address(optionalLeaf(e, "StrtNm"), optionalLeaf(e, "BldgNb"), optionalLeaf(e, "PstCd"),
                Xmls.leaf(Xmls.need(e, NS, "TwnNm")), Xmls.leaf(Xmls.need(e, NS, "Ctry")), lines);
    }

    private static String optionalLeaf(Element parent, String name) {
        Element e = Xmls.child(parent, NS, name);
        return e == null ? null : Xmls.leaf(e);
    }

    private static Element payment(Document doc, Payment p) {
        Element e = el(doc, "PmtInf");
        text(doc, e, "PmtInfId", p.paymentId);
        text(doc, e, "PmtMtd", "TRF");
        text(doc, e, "NbOfTxs", Integer.toString(p.credits.size()));
        Money sum = null;
        for (Credit c : p.credits) {
            sum = sum == null ? c.amount : sum.plus(c.amount);
        }
        text(doc, e, "CtrlSum", sum.format());
        Element when = el(doc, "ReqdExctnDt");
        e.appendChild(when);
        text(doc, when, "Dt", p.requestedDate);
        Element dbtr = el(doc, "Dbtr");
        e.appendChild(dbtr);
        text(doc, dbtr, "Nm", p.debtorName);
        writeAddress(doc, dbtr, p.debtorAddress);
        account(doc, e, "DbtrAcct", p.debtorIban);
        agent(doc, e, "DbtrAgt", p.debtorBic);
        for (Credit c : p.credits) {
            e.appendChild(credit(doc, c));
        }
        return e;
    }

    private static Element credit(Document doc, Credit c) {
        Element e = el(doc, "CdtTrfTxInf");
        Element pmt = el(doc, "PmtId");
        e.appendChild(pmt);
        text(doc, pmt, "EndToEndId", c.endToEndId);
        Element wrap = el(doc, "Amt");
        e.appendChild(wrap);
        Element amt = el(doc, "InstdAmt");
        amt.setAttribute("Ccy", c.amount.currency());
        amt.setTextContent(c.amount.format());
        wrap.appendChild(amt);
        if (c.creditorBic != null) {
            agent(doc, e, "CdtrAgt", c.creditorBic);
        }
        Element who = el(doc, "Cdtr");
        e.appendChild(who);
        text(doc, who, "Nm", c.creditorName);
        writeAddress(doc, who, c.creditorAddress);
        account(doc, e, "CdtrAcct", c.creditorIban);
        if (c.remittance != null) {
            Element r = el(doc, "RmtInf");
            e.appendChild(r);
            text(doc, r, "Ustrd", c.remittance);
        }
        return e;
    }

    private static void writeAddress(Document doc, Element parent, Pacs008.Address address) {
        Element a = el(doc, "PstlAdr");
        parent.appendChild(a);
        if (address.street() != null) {
            text(doc, a, "StrtNm", address.street());
        }
        if (address.building() != null) {
            text(doc, a, "BldgNb", address.building());
        }
        if (address.postCode() != null) {
            text(doc, a, "PstCd", address.postCode());
        }
        text(doc, a, "TwnNm", address.town());
        text(doc, a, "Ctry", address.country());
        for (String line : address.addressLines()) {
            text(doc, a, "AdrLine", line);
        }
    }

    private static void account(Document doc, Element parent, String tag, String iban) {
        Element a = el(doc, tag);
        parent.appendChild(a);
        Element id = el(doc, "Id");
        a.appendChild(id);
        text(doc, id, "IBAN", iban);
    }

    private static void agent(Document doc, Element parent, String tag, String bic) {
        Element a = el(doc, tag);
        parent.appendChild(a);
        Element fin = el(doc, "FinInstnId");
        a.appendChild(fin);
        text(doc, fin, "BICFI", bic);
    }

    private static List<Element> children(Element parent, String name) {
        List<Element> out = new ArrayList<>();
        var kids = parent.getChildNodes();
        for (int i = 0; i < kids.getLength(); i++) {
            var n = kids.item(i);
            if (n instanceof Element e && name.equals(e.getLocalName()) && NS.equals(e.getNamespaceURI())) {
                out.add(e);
            }
        }
        return out;
    }

    private static Element el(Document doc, String name) {
        return doc.createElementNS(NS, name);
    }

    private static void text(Document doc, Element parent, String name, String value) {
        Element e = el(doc, name);
        e.setTextContent(value);
        parent.appendChild(e);
    }
}
