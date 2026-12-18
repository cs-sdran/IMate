"""Generate non-private interview fixtures and their annotated ground truth."""
import json
from pathlib import Path
from xml.sax.saxutils import escape
from zipfile import ZipFile, ZIP_DEFLATED

from reportlab.pdfgen import canvas

ROOT = Path(__file__).resolve().parent
QA = [
    ("Java", "What is polymorphism?", "An interface or superclass reference can refer to different concrete implementations."),
    ("Java", "What is method overloading?", "Methods share a name and differ in their parameter lists."),
    ("Java", "What does final mean on a variable?", "The variable can be assigned only once."),
    ("Java", "What is a checked exception?", "An exception that Java requires callers to catch or declare."),
    ("Java", "What is encapsulation?", "Hide implementation details behind a public interface."),
    ("Java", "What is immutability?", "An object's observable state cannot change after construction."),
    ("Java", "What does equals compare?", "It compares equality according to the implementation of the method."),
    ("JVM", "What is the heap?", "A memory region used for objects and arrays."),
    ("JVM", "What is a stack frame?", "Storage for a method invocation, including local variables and the operand stack."),
    ("JVM", "What is garbage collection?", "Automatic reclamation of memory that is no longer reachable."),
    ("JVM", "What is a class loader?", "A component that loads classes into the JVM."),
    ("JVM", "What is bytecode?", "An instruction representation executed by the JVM."),
    ("并发", "What is a race condition?", "A result that depends on the timing of concurrent operations."),
    ("并发", "What is a deadlock?", "A cycle of waiting in which the participants cannot proceed."),
    ("并发", "What is mutual exclusion?", "Only one participant at a time can enter a protected critical section."),
    ("并发", "What is starvation?", "An operation cannot obtain the resources needed to progress for an extended time."),
    ("并发", "What is atomicity?", "An operation is observed as an indivisible unit."),
    ("并发", "What is a semaphore?", "A synchronization primitive managing a count of available permits."),
    ("MySQL", "What is a primary key?", "A constraint uniquely identifying each row and disallowing null key values."),
    ("MySQL", "What is a foreign key?", "A constraint checking a reference to a key in another or the same table."),
    ("MySQL", "What is a transaction?", "A group of operations with a defined commit or rollback boundary."),
    ("MySQL", "What is a database index?", "A data structure used to speed access to selected rows."),
    ("MySQL", "What is a composite index?", "An index formed over multiple columns."),
    ("MySQL", "What is isolation?", "The degree to which concurrent transactions are separated from each other."),
    ("MySQL", "What is durability?", "Committed changes persist according to the database's durability guarantees."),
    ("Redis", "What is a cache miss?", "A requested value is absent from the cache."),
    ("Redis", "What does TTL mean?", "Time to live, the remaining lifetime of an expiring key."),
    ("Redis", "What is cache eviction?", "Removal of entries under a configured replacement policy."),
    ("Redis", "What is a hash data structure?", "A collection of field-value pairs."),
    ("Redis", "What is a sorted set?", "Unique members associated with scores and ordered by those scores."),
    ("计算机网络", "What is TCP?", "A reliable, ordered byte-stream transport protocol."),
    ("计算机网络", "What is UDP?", "A datagram transport protocol without built-in reliable delivery."),
    ("计算机网络", "What is DNS?", "A system for resolving domain names and other resource records."),
    ("计算机网络", "What is HTTP?", "An application-layer request-response protocol."),
    ("计算机网络", "What is TLS?", "A protocol providing protected communication over a network."),
    ("计算机网络", "What is a port?", "A transport-layer number used to identify an endpoint on a host."),
    ("操作系统", "What is a process?", "An executing program with associated resources and address space."),
    ("操作系统", "What is a thread?", "A schedulable execution sequence within a process."),
    ("操作系统", "What is virtual memory?", "An abstraction mapping virtual addresses to physical memory or other backing."),
    ("操作系统", "What is a page fault?", "An exception triggered when a memory access requires address translation handling."),
    ("数据结构与算法", "What is a stack?", "A last-in-first-out collection."),
    ("数据结构与算法", "What is a queue?", "A first-in-first-out collection."),
    ("数据结构与算法", "What is binary search?", "Search a sorted range by repeatedly narrowing it using the midpoint."),
    ("数据结构与算法", "What is a hash table?", "A map implementation using a hash function to locate entries."),
    ("数据结构与算法", "What is a tree?", "A connected acyclic graph, often represented with parent-child links."),
    ("Spring", "What is dependency injection?", "Providing an object's dependencies from outside that object."),
    ("Spring", "What is inversion of control?", "A framework or container manages responsibilities normally controlled by application code."),
    ("Spring", "What is a bean?", "An object managed by the Spring container."),
    ("消息队列", "What is a producer?", "A component that publishes messages to a messaging system."),
    ("消息队列", "What is a consumer?", "A component that receives messages from a messaging system."),
]

truth = []

for filename, begin, end, columns in [("ordinary.pdf", 0, 18, 1), ("columns.pdf", 18, 36, 2)]:
    pdf = canvas.Canvas(str(ROOT / filename), invariant=True)
    per_page = 6 if columns == 1 else 8
    for index in range(begin, end):
        local = index - begin
        if local % per_page == 0:
            if local:
                pdf.showPage()
            pdf.drawString(40, 810, "IMate synthetic interview notes")
        page = local // per_page + 1
        row = local % per_page
        x = 40 if columns == 1 or row < 4 else 315
        y = 770 - (row if columns == 1 else row % 4) * 110
        category, title, answer = QA[index]
        pdf.setFont("Helvetica-Bold", 10)
        pdf.drawString(x, y, f"{index+1}. {title}")
        pdf.setFont("Helvetica", 9)
        words = answer.split()
        line = ""
        for word in words:
            if len(line + word) > (65 if columns == 1 else 42):
                pdf.drawString(x, y - 17, line)
                y -= 14
                line = ""
            line += word + " "
        pdf.drawString(x, y - 17, line)
        truth.append(dict(file=filename, page=page, category=category, title=title, answer=answer))
    pdf.save()

def paragraph(text):
    return '<w:p><w:r><w:t xml:space="preserve">' + escape(text) + '</w:t></w:r></w:p>'

body = []
for index in range(36, 50):
    category, title, answer = QA[index]
    body.append(paragraph(f"{index+1}. {title}"))
    body.append(paragraph(answer))
    truth.append(dict(file="table-code.docx", paragraph=2*(index-36)+1, category=category, title=title, answer=answer))
body.append('<w:tbl><w:tr><w:tc>' + paragraph('Code sample') + '</w:tc><w:tc>' + paragraph('    int count = 0;') + '</w:tc></w:tr></w:tbl>')
body.append('<w:p><w:r><w:t>Line one</w:t><w:br/><w:t>    Line two</w:t><w:tab/><w:t>tab</w:t></w:r></w:p>')
with ZipFile(ROOT / 'table-code.docx', 'w', ZIP_DEFLATED) as doc:
    doc.writestr('[Content_Types].xml', '<?xml version="1.0"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="xml" ContentType="application/xml"/><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>')
    doc.writestr('_rels/.rels', '<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>')
    doc.writestr('word/document.xml', '<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>' + ''.join(body) + '</w:body></w:document>')

pdf = canvas.Canvas(str(ROOT / "scan-like.pdf"), invariant=True)
pdf.rect(60, 60, 400, 700, stroke=1, fill=0)
pdf.line(70, 650, 450, 650)
pdf.save()
(ROOT / "broken.pdf").write_bytes(b"%PDF-1.7\ninvalid fixture")
(ROOT / "expected.json").write_text(json.dumps(truth, ensure_ascii=False, indent=2), encoding="utf-8")
