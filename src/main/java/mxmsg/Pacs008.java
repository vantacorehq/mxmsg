package mxmsg;

import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** pacs.008.001.08, the subset a customer credit transfer needs. No network. */
public final class Pacs008 {
    public static final String NS = "urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08";

    private Pacs008() {}

    public record Address(
            String street,
            String building,
            String postCode,
            String town,
            String country,
            List<String> addressLines) {
        public Address {
            street = Rules.optional(street, 70, "BAD_ADDRESS");
            building = Rules.optional(building, 16, "BAD_ADDRESS");
            postCode = Rules.optional(postCode, 16, "BAD_ADDRESS");
            town = Rules.token(town, 35, "BAD_ADDRESS");
            country = Rules.country(country);
            if (addressLines == null) {
                addressLines = List.of();
            } else {
                if (addressLines.stream().anyMatch(line -> line == null)) {
                    throw new MxException("BAD_ADDRESS", "null address line");
                }
                addressLines = List.copyOf(addressLines);
            }
            if (addressLines.size() > 2) {
                throw new MxException("BAD_ADDRESS", "at most two AdrLine elements");
            }
            for (String line : addressLines) {
                Rules.token(line, 70, "BAD_ADDRESS");
            }
        }

        public Address(String street, String building, String postCode, String town, String country) {
            this(street, building, postCode, town, country, List.of());
        }
    }

    public record Tx(
            String instrId,
            String endToEndId,
            String uetr,
            Money amount,
            String settlementDate,
            String chargeBearer,
            String debtorName,
            Address debtorAddress,
            String debtorIban,
            String debtorBic,
            String creditorName,
            Address creditorAddress,
            String creditorIban,
            String creditorBic,
            String remittance) {
        public Tx {
            instrId = Rules.optional(instrId, 35, "BAD_ID");
            endToEndId = Rules.token(endToEndId, 35, "BAD_ID");
            uetr = Rules.uetr(uetr);
            if (amount == null || debtorAddress == null || creditorAddress == null) {
                throw new MxException("BAD_XML", "missing party");
            }
            settlementDate = Rules.date(settlementDate);
            if (chargeBearer == null || !chargeBearer.matches("SHAR|DEBT|CRED")) {
                throw new MxException("BAD_XML", "charge bearer");
            }
            debtorName = Rules.token(debtorName, 140, "BAD_ADDRESS");
            creditorName = Rules.token(creditorName, 140, "BAD_ADDRESS");
            debtorIban = Iban.validate(debtorIban);
            creditorIban = Iban.validate(creditorIban);
            debtorBic = Rules.bic(debtorBic);
            creditorBic = Rules.bic(creditorBic);
            remittance = Rules.optional(remittance, 140, "BAD_ID");
        }
    }

    public record Message(
            String msgId,
            String created,
            String settlementMethod,
            String instructingBic,
            String instructedBic,
            List<Tx> transactions) {
        public Message {
            msgId = Rules.token(msgId, 35, "BAD_ID");
            created = Rules.dateTime(created);
            if (settlementMethod == null || !settlementMethod.matches("INDA|INGA|COVE|CLRG")) {
                throw new MxException("BAD_XML", "settlement method");
            }
            instructingBic = Rules.bic(instructingBic);
            instructedBic = Rules.bic(instructedBic);
            if (transactions == null || transactions.isEmpty() || transactions.size() > 1000) {
                throw new MxException("BAD_COUNT", "transactions");
            }
            if (transactions.stream().anyMatch(tx -> tx == null)) {
                throw new MxException("BAD_COUNT", "null transaction");
            }
            String currency = transactions.get(0).amount.currency();
            for (Tx tx : transactions) {
                if (!currency.equals(tx.amount.currency())) {
                    throw new MxException("BAD_MONEY", "mixed currencies");
                }
            }
            transactions = List.copyOf(transactions);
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
            Element body = el(doc, "FIToFICstmrCdtTrf");
            root.appendChild(body);
            Element hdr = el(doc, "GrpHdr");
            body.appendChild(hdr);
            text(doc, hdr, "MsgId", m.msgId);
            text(doc, hdr, "CreDtTm", m.created);
            text(doc, hdr, "NbOfTxs", Integer.toString(m.transactions.size()));
            Element sttlm = el(doc, "SttlmInf");
            hdr.appendChild(sttlm);
            text(doc, sttlm, "SttlmMtd", m.settlementMethod);
            for (Tx tx : m.transactions) {
                body.appendChild(txEl(doc, tx, m));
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
        Element body = Xmls.need(root, NS, "FIToFICstmrCdtTrf");
        Xmls.noExtras(root, NS, "FIToFICstmrCdtTrf");
        Element hdr = Xmls.need(body, NS, "GrpHdr");
        String msgId = Xmls.leaf(Xmls.need(hdr, NS, "MsgId"));
        String created = Xmls.leaf(Xmls.need(hdr, NS, "CreDtTm"));
        String count = Xmls.leaf(Xmls.need(hdr, NS, "NbOfTxs"));
        Element sttlm = Xmls.need(hdr, NS, "SttlmInf");
        String method = Xmls.leaf(Xmls.need(sttlm, NS, "SttlmMtd"));
        Xmls.noExtras(sttlm, NS, "SttlmMtd");
        Xmls.noExtras(hdr, NS, "MsgId", "CreDtTm", "NbOfTxs", "SttlmInf");
        List<Element> txs = children(body, "CdtTrfTxInf");
        if (!count.equals(Integer.toString(txs.size()))) {
            throw new MxException("BAD_COUNT", "NbOfTxs");
        }
        if (txs.isEmpty()) {
            throw new MxException("BAD_COUNT", "transactions");
        }
        String instg = null;
        String instd = null;
        List<Tx> out = new ArrayList<>();
        for (Element tx : txs) {
            Tx parsed = readTx(tx);
            String a = Xmls.leaf(Xmls.need(Xmls.need(Xmls.need(tx, NS, "InstgAgt"), NS, "FinInstnId"), NS, "BICFI"));
            String b = Xmls.leaf(Xmls.need(Xmls.need(Xmls.need(tx, NS, "InstdAgt"), NS, "FinInstnId"), NS, "BICFI"));
            if (instg == null) {
                instg = a;
                instd = b;
            } else if (!instg.equals(a) || !instd.equals(b)) {
                throw new MxException("BAD_BIC", "agents differ inside one message");
            }
            out.add(parsed);
        }
        Xmls.noExtras(body, NS, "GrpHdr", "CdtTrfTxInf");
        return new Message(msgId, created, method, instg, instd, out);
    }

    private static Tx readTx(Element tx) {
        Element pmt = Xmls.need(tx, NS, "PmtId");
        String instr = optionalLeaf(pmt, "InstrId");
        String e2e = Xmls.leaf(Xmls.need(pmt, NS, "EndToEndId"));
        String uetr = Xmls.leaf(Xmls.need(pmt, NS, "UETR"));
        Xmls.noExtras(pmt, NS, "InstrId", "EndToEndId", "UETR");
        Element amt = Xmls.need(tx, NS, "IntrBkSttlmAmt");
        String ccy = amt.getAttribute("Ccy");
        Money money = Money.parse(ccy, Xmls.leaf(amt));
        String date = Xmls.leaf(Xmls.need(tx, NS, "IntrBkSttlmDt"));
        String chrg = Xmls.leaf(Xmls.need(tx, NS, "ChrgBr"));
        Party d = party(Xmls.need(tx, NS, "Dbtr"), Xmls.need(tx, NS, "DbtrAcct"), Xmls.need(tx, NS, "DbtrAgt"));
        Party c = party(Xmls.need(tx, NS, "Cdtr"), Xmls.need(tx, NS, "CdtrAcct"), Xmls.need(tx, NS, "CdtrAgt"));
        String rem = null;
        Element rmt = Xmls.child(tx, NS, "RmtInf");
        if (rmt != null) {
            rem = Xmls.leaf(Xmls.need(rmt, NS, "Ustrd"));
            Xmls.noExtras(rmt, NS, "Ustrd");
        }
        Xmls.noExtras(tx, NS, "PmtId", "IntrBkSttlmAmt", "IntrBkSttlmDt", "ChrgBr", "InstgAgt", "InstdAgt",
                "Dbtr", "DbtrAcct", "DbtrAgt", "CdtrAgt", "Cdtr", "CdtrAcct", "RmtInf");
        return new Tx(instr, e2e, uetr, money, date, chrg, d.name, d.address, d.iban, d.bic, c.name, c.address, c.iban, c.bic, rem);
    }

    private record Party(String name, Address address, String iban, String bic) {}

    private static Party party(Element who, Element acct, Element agt) {
        String name = Xmls.leaf(Xmls.need(who, NS, "Nm"));
        Address address = address(Xmls.need(who, NS, "PstlAdr"));
        Xmls.noExtras(who, NS, "Nm", "PstlAdr");
        Element id = Xmls.need(acct, NS, "Id");
        String iban = Xmls.leaf(Xmls.need(id, NS, "IBAN"));
        Xmls.noExtras(id, NS, "IBAN");
        Xmls.noExtras(acct, NS, "Id");
        Element fin = Xmls.need(agt, NS, "FinInstnId");
        String bic = Xmls.leaf(Xmls.need(fin, NS, "BICFI"));
        Xmls.noExtras(fin, NS, "BICFI");
        Xmls.noExtras(agt, NS, "FinInstnId");
        return new Party(name, address, iban, bic);
    }

    private static Address address(Element e) {
        Xmls.noExtras(e, NS, "StrtNm", "BldgNb", "PstCd", "TwnNm", "Ctry", "AdrLine");
        List<String> lines = children(e, "AdrLine").stream().map(Xmls::leaf).toList();
        return new Address(optionalLeaf(e, "StrtNm"), optionalLeaf(e, "BldgNb"), optionalLeaf(e, "PstCd"),
                Xmls.leaf(Xmls.need(e, NS, "TwnNm")), Xmls.leaf(Xmls.need(e, NS, "Ctry")), lines);
    }

    private static String optionalLeaf(Element parent, String name) {
        Element e = Xmls.child(parent, NS, name);
        return e == null ? null : Xmls.leaf(e);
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

    private static Element txEl(Document doc, Tx tx, Message m) {
        Element e = el(doc, "CdtTrfTxInf");
        Element pmt = el(doc, "PmtId");
        e.appendChild(pmt);
        if (tx.instrId != null) {
            text(doc, pmt, "InstrId", tx.instrId);
        }
        text(doc, pmt, "EndToEndId", tx.endToEndId);
        text(doc, pmt, "UETR", tx.uetr);
        Element amt = el(doc, "IntrBkSttlmAmt");
        amt.setAttribute("Ccy", tx.amount.currency());
        amt.setTextContent(tx.amount.format());
        e.appendChild(amt);
        text(doc, e, "IntrBkSttlmDt", tx.settlementDate);
        text(doc, e, "ChrgBr", tx.chargeBearer);
        agent(doc, e, "InstgAgt", m.instructingBic);
        agent(doc, e, "InstdAgt", m.instructedBic);
        party(doc, e, "Dbtr", tx.debtorName, tx.debtorAddress);
        account(doc, e, "DbtrAcct", tx.debtorIban);
        agent(doc, e, "DbtrAgt", tx.debtorBic);
        agent(doc, e, "CdtrAgt", tx.creditorBic);
        party(doc, e, "Cdtr", tx.creditorName, tx.creditorAddress);
        account(doc, e, "CdtrAcct", tx.creditorIban);
        if (tx.remittance != null) {
            Element r = el(doc, "RmtInf");
            e.appendChild(r);
            text(doc, r, "Ustrd", tx.remittance);
        }
        return e;
    }

    private static void party(Document doc, Element parent, String tag, String name, Address address) {
        Element p = el(doc, tag);
        parent.appendChild(p);
        text(doc, p, "Nm", name);
        Element a = el(doc, "PstlAdr");
        p.appendChild(a);
        if (address.street != null) {
            text(doc, a, "StrtNm", address.street);
        }
        if (address.building != null) {
            text(doc, a, "BldgNb", address.building);
        }
        if (address.postCode != null) {
            text(doc, a, "PstCd", address.postCode);
        }
        text(doc, a, "TwnNm", address.town);
        text(doc, a, "Ctry", address.country);
        for (String line : address.addressLines) {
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

    private static Element el(Document doc, String name) {
        return doc.createElementNS(NS, name);
    }

    private static void text(Document doc, Element parent, String name, String value) {
        Element e = el(doc, name);
        e.setTextContent(value);
        parent.appendChild(e);
    }
}
