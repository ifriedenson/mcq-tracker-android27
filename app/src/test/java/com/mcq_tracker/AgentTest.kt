package com.mcq_tracker

import com.mcq_tracker.domain.Agent
import com.mcq_tracker.domain.AgentEdits
import com.mcq_tracker.domain.AgentProviders
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentTest {
    @Test
    fun `the four tutor roles keep the plugin prompt text`() {
        assertEquals(4, Agent.ROLES.size)
        assertEquals("Private tutor", Agent.role("unknown").label)
        assertTrue(Agent.roleInstruction("private").startsWith("You are a patient private tutor"))
        assertTrue(Agent.roleInstruction("socratic").contains("Do not give the answer immediately"))
        assertTrue(Agent.roleInstruction("objective").contains("atomic learning objectives"))
        assertTrue(Agent.roleInstruction("language").contains("friendly language partner"))
        assertEquals("private", Agent.normalizeRole("PRIVATE"))
        assertEquals("private", Agent.normalizeRole("nope"))
    }

    @Test
    fun `tutor commands parse slash and rest`() {
        val guide = Agent.parseCommand("  /guide fractions  ")
        assertNotNull(guide)
        assertEquals("guide", guide!!.id)
        assertEquals("fractions", guide.rest)
        assertEquals("/guide", guide.command)
        assertTrue(guide.prompt.startsWith("Guide me with one question at a time"))
        assertNull(Agent.parseCommand("/not-a-command"))
        assertNull(Agent.parseCommand("please /guide"))
        assertEquals(7, Agent.COMMANDS.size)
    }

    @Test
    fun `general context keeps roles, tracking warning and mode boundary`() {
        val tutor = Agent.generalContext("tutor", "socratic")
        assertTrue(tutor.startsWith(Agent.roleInstruction("socratic")))
        assertTrue(tutor.contains("Never change the tracking properties"))
        assertTrue(tutor.contains("File editing is disabled in this chat; answer from the conversation only."))
        assertTrue(tutor.contains("TUTOR COMMANDS:"))
        assertFalse(tutor.contains("You may read and edit files"))
        val agent = Agent.generalContext("agent", "private")
        assertTrue(agent.contains("You may read and edit files in the vault when asked."))
    }

    @Test
    fun `agent mode adds the allow-listed tool protocol`() {
        val prompt = Agent.buildSystemPrompt("agent", "private", null, Agent.ContextOptions())
        assertTrue(prompt.contains("Direct API agent mode uses an allow-listed tool protocol."))
        assertTrue(prompt.contains("create_question"))
        assertTrue(prompt.contains("create_card"))
        assertTrue(prompt.contains("update_section"))
        assertFalse(Agent.buildSystemPrompt("tutor", "private", null, Agent.ContextOptions()).contains("allow-listed tool protocol"))
    }

    @Test
    fun `budget uses four characters per token and refuses over the ceiling`() {
        val ok = Agent.budgetState(listOf("message" to "x".repeat(480)))
        assertEquals(120, ok.tokens)
        assertEquals("ok", ok.level)
        assertFalse(ok.over)
        val warn = Agent.budgetState(listOf("message" to "x".repeat(38_400)))
        assertEquals("warn", warn.level)
        assertTrue(warn.warn)
        val over = Agent.budgetState(listOf("message" to "x".repeat(48_004)))
        assertTrue(over.over)
        assertEquals("over", over.level)
        assertTrue(Agent.budgetRefusal(over).contains("over the local 12,000-token chat budget"))
        assertEquals("12,000", Agent.formatTokenCount(12000))
    }

    @Test
    fun `mentions normalize folders, de-duplicate and cap at eight`() {
        val tokens = (1..9).joinToString(" ") { "@[[Folder/Note$it.md]]" } + " @[[Folder/]] @[[../bad]]"
        val parsed = Agent.parseMentionTokens(tokens)
        assertEquals(8, parsed.size)
        assertEquals("note", parsed.first().kind)
        assertEquals("Folder/Note1.md", parsed.first().path)
        val folder = Agent.normalizeMention("Folder/")
        assertNotNull(folder)
        assertEquals("folder", folder!!.kind)
        assertEquals("@[[Folder/]]", Agent.mentionToken(folder))
        assertNull(Agent.normalizeMention("../secret.md"))
        assertNull(Agent.normalizeMention("bad/./path.md"))
        val candidates = Agent.mentionCandidates(
            listOf("Biology/Cell.md", "Chemistry/Atom.md", "Notes/Other.md"),
            listOf("Biology"),
            "cell"
        )
        assertEquals("Biology/Cell.md", candidates.first { it.kind == "note" }.path)
    }

    @Test
    fun `note context strips frontmatter and caps body and selection`() {
        val raw = Agent.NoteContext(
            " Questions/Q1.md ",
            "Q1",
            "---\nresult: correct\n---\nBody " + "x".repeat(7000),
            "s".repeat(2500)
        )
        val note = Agent.normalizeNoteContext(raw)
        assertEquals("Questions/Q1.md", note.path)
        assertFalse(note.text.contains("result: correct"))
        assertTrue(note.text.length < 6100)
        assertTrue(note.text.endsWith("[truncated]"))
        assertTrue(note.selection.length < 2100)
        assertTrue(note.selection.endsWith("[truncated]"))
        val block = Agent.buildCurrentNoteContext(note, Agent.ContextOptions(includeNote = true, includeSelection = true))
        assertTrue(block.startsWith("CURRENT NOTE CONTEXT"))
        assertTrue(block.contains("SELECTED TEXT:"))
        assertEquals("", Agent.buildCurrentNoteContext(note, Agent.ContextOptions()))
    }

    @Test
    fun `retrieval ranks passages and cites line numbers`() {
        val docs = listOf(
            Agent.Document(
                "Biology/Cell.md",
                "# Cell\n\nThe mitochondrion makes ATP through respiration.\n\n## Osmosis\n\nWater moves across a membrane."
            ),
            Agent.Document(
                "Chemistry/Atom.md",
                "# Atom\n\nProtons and neutrons sit in the nucleus. Electrons orbit outside."
            )
        )
        val hits = Agent.searchText(docs, "mitochondrion ATP respiration")
        assertEquals(1, hits.size)
        assertEquals("Biology/Cell.md", hits.first().path)
        assertTrue(hits.first().snippet.contains("mitochondrion"))
        val block = Agent.excerptBlock(hits)
        assertTrue(block.contains("[[Biology/Cell.md#L"))
        assertEquals(listOf("mitochondrion", "atp", "respiration"), Agent.terms("The mitochondrion ATP respiration and"))
        assertTrue(Agent.searchText(docs, "the and").isEmpty())
    }

    @Test
    fun `tool proposals validate all three allow-listed actions`() {
        val reply = """
            Here is what I suggest.
            ```mcqtool
            {"tool":"create_question","question":"What is 2 + 2?","choices":["3","4"],"answer":"B","explanation":"Two pairs make four.","course":"Math","difficulty":"easy"}
            ```
            ```mcqtool
            {"tool":"create_card","front":"Mitochondrion","back":"Makes ATP","deck":"Biology"}
            ```
            ```mcqtool
            {"tool":"update_section","path":"Notes/Q1.md","heading":"My Notes","content":"Remember the units."}
            ```
        """.trimIndent()
        val parsed = Agent.parseProposals(reply)
        assertEquals(3, parsed.proposals.size)
        assertTrue(parsed.errors.isEmpty())
        val question = parsed.proposals[0] as Agent.Proposal.CreateQuestion
        assertEquals("B", question.answer)
        assertEquals(2, question.choices.size)
        val card = parsed.proposals[1] as Agent.Proposal.CreateCard
        assertEquals("Makes ATP", card.back)
        val section = parsed.proposals[2] as Agent.Proposal.UpdateSection
        assertEquals("My Notes", section.heading)
        assertTrue(Agent.proposalPreview(card).startsWith("Front: Mitochondrion"))
    }

    @Test
    fun `tool proposals reject unsafe or malformed actions`() {
        val reply = """
            ```mcqtool
            {"tool":"create_question","question":"No","choices":["A"],"answer":"A"}
            ```
            ```mcqtool
            {"tool":"update_section","path":"Notes/Q1.md","heading":"Frontmatter","content":"x"}
            ```
            ```mcqtool
            {"tool":"delete_note","path":"Notes/Q1.md"}
            ```
            ```mcqtool
            not json
            ```
        """.trimIndent()
        val parsed = Agent.parseProposals(reply)
        assertTrue(parsed.proposals.isEmpty())
        assertTrue(parsed.errors.contains("A question needs at least five characters."))
        assertTrue(parsed.errors.any { it.contains("not on the allowed list") })
        assertTrue(parsed.errors.any { it.startsWith("Unknown tool: delete_note") })
        assertTrue(parsed.errors.contains("A tool block was not valid JSON."))
    }

    @Test
    fun `replace section changes only the safe heading body`() {
        val source = "# Q1\n\n---\n\n## Question\n\nOld question\n\n## My Notes\n\nOld note"
        val next = Agent.replaceSection(source, "My Notes", "New note")
        assertTrue(next.contains("## Question\n\nOld question"))
        assertTrue(next.contains("New note"))
        assertFalse(next.contains("Old note"))
        try {
            Agent.replaceSection(source, "Frontmatter", "x")
            throw AssertionError("unsafe heading accepted")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("not allowed"))
        }
    }

    @Test
    fun `history is bounded and starts at a user turn`() {
        val rows = mutableListOf(Agent.Message("assistant", "orphan"))
        repeat(45) { index -> rows += Agent.Message(if (index % 2 == 0) "user" else "assistant", "m$index") }
        val normalized = Agent.normalizeHistory(rows)
        assertTrue(normalized.size <= Agent.MAX_MESSAGES)
        assertEquals("user", normalized.first().role)
        assertEquals("Study agent chat", Agent.titleFromMessages(listOf(Agent.Message("assistant", "x"))))
        assertEquals("A very long question", Agent.titleFromMessages(listOf(Agent.Message("user", "  A very   long question  "))))
        val exported = Agent.chatMarkdown(Agent.Session("id", " Revision ", listOf(Agent.Message("user", "hi"), Agent.Message("assistant", "hello"))), Instant.parse("2026-12-06T12:00:00Z"))
        assertTrue(exported.startsWith("# Revision"))
        assertTrue(exported.contains("_2026-12-06_"))
        assertTrue(exported.contains("## You"))
        assertTrue(exported.contains("## Assistant"))
    }

    @Test
    fun `branch plans rewind and fork with the plugin reasons`() {
        val messages = listOf(
            Agent.Message("user", "first"),
            Agent.Message("assistant", "one"),
            Agent.Message("user", "second"),
            Agent.Message("assistant", "two")
        )
        assertEquals(2, Agent.indexForTurn(messages, 1))
        assertEquals(1, Agent.lastTurnNumber(messages))
        val rewind = Agent.branchPlan(messages, 2)
        assertTrue(rewind.ok)
        assertEquals(2, rewind.messages.size)
        assertEquals("second", rewind.text)
        val fork = Agent.forkPlan(messages, 2, "My chat")
        assertEquals("My chat (fork)", fork.title)
        assertFalse(Agent.branchPlan(messages, 0).ok)
        assertEquals("This is the first question. There is nothing before it to keep.", Agent.branchReason("first"))
        assertEquals("Rewind and fork start from a question, not a reply.", Agent.branchReason("not-user"))
    }

    @Test
    fun `compact folds old turns and keeps recent messages verbatim`() {
        val messages = (1..24).map { index ->
            Agent.Message(if (index % 2 == 1) "user" else "assistant", if (index <= 20) "m$index " + "long older turn ".repeat(60) else "recent $index")
        }
        val result = Agent.compact(messages, limit = 1200)
        assertTrue(result.ok)
        assertTrue(result.removed > 0)
        assertTrue(result.kept in 2..4)
        assertTrue(result.messages.first().content.startsWith("[Earlier conversation summary"))
        assertEquals(messages.last().content, result.messages.last().content)
        val tiny = Agent.compact(listOf(Agent.Message("user", "one")), limit = 100)
        assertFalse(tiny.ok)
        assertTrue(tiny.reason.contains("nothing old enough"))
    }

    @Test
    fun `memory is bounded, de-duplicated and redacts secrets`() {
        val secret = "api_key=super-secret-value"
        val (reason, facts) = Agent.addFact(emptyList(), "My exam is on Friday. $secret")
        assertEquals("", reason)
        assertEquals(1, facts.size)
        assertFalse(facts.first().text.contains("super-secret-value"))
        assertTrue(facts.first().text.contains("[redacted]"))
        val (duplicate, _) = Agent.addFact(facts, facts.first().text)
        assertEquals("duplicate", duplicate)
        val many = (1..55).map { Agent.Fact("id-$it", "fact $it") }
        assertEquals(Agent.MAX_FACTS, Agent.normalizeFacts(many).size)
        assertTrue(Agent.factBlock(facts).startsWith("USER-SAVED MEMORY"))
        assertEquals("Memory holds at most 50 facts. Remove one first.", Agent.memoryReason("full"))
        assertTrue(Agent.redactSecrets("Bearer abcdefghijklmnop").contains("[redacted]"))
    }

    @Test
    fun `skills projects and PDFs enforce their local limits`() {
        val skills = (1..25).map { Agent.Skill("folder/s$it.md", "S$it", "x".repeat(5000)) }
        val normalizedSkills = Agent.normalizeSkills(skills)
        assertEquals(20, normalizedSkills.size)
        assertEquals(4000, normalizedSkills.first().text.length)
        val block = Agent.skillBlock(normalizedSkills)
        assertTrue(block.length <= Agent.MAX_SKILL_BLOCK + 30)
        val projects = (1..35).map { Agent.Project("p$it", "Project $it") }
        assertEquals(30, Agent.normalizeProjects(projects).size)
        val pdfs = (1..5).map { Agent.PdfAttachment("Files/p$it.pdf", 90, "x".repeat(13000)) }
        val normalizedPdfs = Agent.normalizePdfs(pdfs)
        assertTrue(normalizedPdfs.size in 1..3)
        assertTrue(normalizedPdfs.all { it.pages == 40 })
        assertTrue(normalizedPdfs.sumOf { it.text.length } <= 24000)
        assertEquals("[[Files/p1.pdf#page=3]]", Agent.pdfCitation(normalizedPdfs.first(), 3))
    }

    @Test
    fun `edit review diffs, bounds and journals`() {
        val diff = AgentEdits.diffPreview("a\nb\nc", "a\nB\nc")
        assertEquals(1, diff.added)
        assertEquals(1, diff.removed)
        assertTrue(diff.lines.any { it.kind == "context" && it.text == "a" })
        assertEquals("modified", AgentEdits.changeFor("Q1.md", "a", "b").status)
        assertEquals("added", AgentEdits.changeFor("Q1.md", null, "b").status)
        val changes = AgentEdits.compareSnapshots(mapOf("A.md" to "old", "B.md" to "same"), mapOf("A.md" to "new", "B.md" to "same", "C.md" to "new"))
        assertEquals(2, changes.size)
        val summary = AgentEdits.summarize(changes)
        assertEquals(1, summary["modified"])
        assertEquals(1, summary["added"])
        val records = (1..12).fold(emptyList<AgentEdits.Record>()) { rows, index ->
            AgentEdits.addRecord(rows, AgentEdits.Record("e$index", index.toLong(), changes))
        }
        assertEquals(AgentEdits.MAX_JOURNAL_RECORDS, records.size)
        val decoded = AgentEdits.decode(AgentEdits.encode(records))
        assertEquals(records.size, decoded.size)
        assertEquals("A.md", decoded.first().changes.first().path)
        val (record, undone) = AgentEdits.undoRecord(records, "e12")
        assertNotNull(record)
        assertTrue(undone.first { it.id == "e12" }.undone)
    }

    @Test
    fun `provider model resolution never invents a model`() {
        val plan = AgentProviders.resolveChatModel(
            backend = "opencode",
            globalModel = "anthropic/claude",
            available = listOf("anthropic/claude"),
            chatModel = "bad-model",
            commandModel = "anthropic/claude"
        )
        assertEquals("anthropic/claude", plan.model)
        assertEquals("command", plan.source)
        assertEquals(1, plan.fallbacks.size)
        assertEquals("provider default", AgentProviders.effectiveModelLabel(AgentProviders.ModelPlan("", "default", "", "", emptyList(), emptyList(), "api")))
        assertFalse(AgentProviders.modelAvailability("bad-model", "opencode", listOf("anthropic/claude")).first)
        assertEquals("command override", AgentProviders.modelSourceLabel("command"))
        assertEquals("guide | provider/model", AgentProviders.parseCommandModelsText("guide | provider/model").entries.first().let { "${it.key} | ${it.value}" })
        assertTrue(AgentProviders.blocker(false).contains("No AI provider is configured"))
        assertEquals("", AgentProviders.blocker(true))
    }
}
