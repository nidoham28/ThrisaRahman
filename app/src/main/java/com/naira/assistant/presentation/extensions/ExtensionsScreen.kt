package com.naira.assistant.presentation.extensions

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.naira.assistant.core.service.FirebaseAuthService
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.core.theme.CardStroke
import com.naira.assistant.core.theme.Night
import com.naira.assistant.core.theme.TextHigh
import com.naira.assistant.core.theme.TextSoft
import com.naira.assistant.core.tools.skill.SkillCatalog
import com.naira.assistant.core.tools.skill.SkillDefinition
import com.naira.assistant.core.tools.skill.SkillOrigin
import com.naira.assistant.core.tools.skill.SkillStore
import com.naira.assistant.core.tools.skill.StoredSkill
import com.naira.assistant.core.tools.skill.skillIdFromTitle
import com.naira.assistant.core.tools.skill.validateSkillInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Extensions screen: where skills — written guidance — are managed.
 *
 * The distinction this screen exists to make visible:
 *
 * - **Plugins** (the neighbouring screen) add *tools*: executable capabilities with schemas.
 * - **Extensions** add *skills*: text instructions that change how the assistant works. They add
 *   no new action, and they cannot widen what the assistant is allowed to do.
 *
 * Built-in skills are listed read-only because they describe the app's own tool contracts. A
 * skill authored here is stored per account and inlined into every prompt, so it shapes replies
 * immediately instead of waiting to be looked up.
 */
@Composable
fun ExtensionsScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onDiscover: () -> Unit = {},
) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { SkillStore(context) }
    val authService = remember { FirebaseAuthService() }
    val scope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var authored by remember { mutableStateOf<List<SkillDefinition>>(emptyList()) }
    var editing by remember { mutableStateOf<SkillDefinition?>(null) }
    var showEditor by rememberSaveable { mutableStateOf(false) }
    var skillToDelete by remember { mutableStateOf<SkillDefinition?>(null) }

    // Reload on every resume: a skill saved here must be visible after a restart, and the catalog
    // the model reads is refreshed from the same source this list renders.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    store.load(authService.currentUser()?.uid).map(StoredSkill::toDefinition)
                }.getOrElse { emptyList() }
            }
            authored = loaded
            SkillCatalog.refreshAuthored(loaded)
            isLoading = false
        }
    }

    val builtIns = remember { SkillCatalog.all.filter { !it.origin.isEditable } }
    val visibleAuthored = remember(authored, searchQuery) {
        if (searchQuery.isBlank()) authored else authored.filter { it.matches(searchQuery) }
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Night)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            TopBar(onBack = onBack, onDiscover = onDiscover)

            SearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            Spacer(Modifier.height(14.dp))

            val sections = buildList {
                if (visibleAuthored.isNotEmpty()) {
                    add(SkillSection("YOUR EXTENSIONS", visibleAuthored, editable = true))
                }
                if (searchQuery.isBlank()) {
                    add(SkillSection("BUILT-IN PLAYBOOKS", builtIns, editable = false))
                }
            }

            when {
                isLoading && authored.isEmpty() -> CenteredMessage(
                    text = "Loading extensions...",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                sections.isEmpty() -> CenteredMessage(
                    text = if (searchQuery.isBlank()) {
                        "No extensions yet. Add one to teach the assistant how you want " +
                            "something done."
                    } else {
                        "No extension matches \"$searchQuery\"."
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sections.forEach { section ->
                        item(key = "header:${section.title}") {
                            SectionHeader(section.title, section.skills.size)
                        }
                        items(section.skills, key = { it.id }) { skill ->
                            if (section.editable) {
                                AuthoredSkillCard(
                                    skill = skill,
                                    onEdit = {
                                        editing = skill
                                        showEditor = true
                                    },
                                    onDelete = { skillToDelete = skill },
                                )
                            } else {
                                BuiltInSkillCard(skill)
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editing = null
                showEditor = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
            containerColor = Aqua,
            contentColor = Night,
        ) {
            Icon(Icons.Outlined.Add, contentDescription = "Add extension")
        }
    }

    if (showEditor) {
        SkillEditorDialog(
            initial = editing,
            onDismiss = {
                showEditor = false
                editing = null
            },
            onSave = { title, summary, guidance, source ->
                val existing = editing
                showEditor = false
                editing = null
                scope.launch {
                    val userId = authService.currentUser()?.uid
                    // A new skill needs a free id; an edit keeps the id it already has so a
                    // conversation that referenced it still resolves.
                    val takenIds = SkillCatalog.all.map(SkillDefinition::id).toSet() -
                        setOfNotNull(existing?.id)
                    val refreshed = withContext(Dispatchers.IO) {
                        runCatching {
                            store.upsert(
                                StoredSkill(
                                    id = existing?.id ?: skillIdFromTitle(title, takenIds),
                                    title = title,
                                    summary = summary,
                                    knowledge = guidance,
                                    origin = source.name,
                                ),
                                userId,
                            ).map(StoredSkill::toDefinition)
                        }.getOrNull()
                    }
                    if (refreshed != null) {
                        authored = refreshed
                        SkillCatalog.refreshAuthored(refreshed)
                    }
                }
            },
        )
    }

    skillToDelete?.let { skill ->
        AlertDialog(
            onDismissRequest = { skillToDelete = null },
            title = { Text("Delete extension") },
            text = { Text("Delete \"${skill.title}\"? The assistant will stop following it.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        skillToDelete = null
                        scope.launch {
                            val userId = authService.currentUser()?.uid
                            val remaining = withContext(Dispatchers.IO) {
                                runCatching {
                                    store.remove(skill.id, userId).map(StoredSkill::toDefinition)
                                }.getOrElse { authored }
                            }
                            authored = remaining
                            SkillCatalog.refreshAuthored(remaining)
                        }
                    },
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { skillToDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

/** One titled group of skills in the list. */
private data class SkillSection(
    val title: String,
    val skills: List<SkillDefinition>,
    val editable: Boolean,
)

/** Free-text match over everything a skill says, so a search also finds a rule inside it. */
private fun SkillDefinition.matches(query: String): Boolean {
    val needle = query.trim()
    if (needle.isEmpty()) return true
    return title.contains(needle, ignoreCase = true) ||
        summary.contains(needle, ignoreCase = true) ||
        id.contains(needle, ignoreCase = true) ||
        knowledge.any { it.contains(needle, ignoreCase = true) } ||
        whenToUse.any { it.contains(needle, ignoreCase = true) }
}

/**
 * Creates or edits one authored skill.
 *
 * The form asks for exactly what a text skill is: a name, a one-line summary of when it applies,
 * and the guidance lines themselves. There is no tool picker, because an extension never grants a
 * capability — the model still reaches tools through the tool finder.
 */
@Composable
private fun SkillEditorDialog(
    initial: SkillDefinition?,
    onDismiss: () -> Unit,
    onSave: (title: String, summary: String, guidance: List<String>, source: SkillOrigin) -> Unit,
) {
    var title by rememberSaveable(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var summary by rememberSaveable(initial?.id) { mutableStateOf(initial?.summary.orEmpty()) }
    var guidance by rememberSaveable(initial?.id) {
        mutableStateOf(initial?.knowledge.orEmpty().joinToString("\n"))
    }
    var error by remember(initial?.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add extension" else "Edit extension") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(
                    text = "An extension is written guidance: it changes how the assistant " +
                        "works, and it never adds a new action. For new capabilities, use " +
                        "Plugins instead.",
                    color = TextSoft,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Title") },
                    singleLine = true,
                    colors = editorFieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = summary,
                    onValueChange = {
                        summary = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("When should this apply?") },
                    placeholder = { Text("For example: when I ask for a refund email") },
                    singleLine = true,
                    colors = editorFieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = guidance,
                    onValueChange = {
                        guidance = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Guidance, one rule per line") },
                    placeholder = { Text("Keep it under 120 words\nAlways use my company name") },
                    minLines = 5,
                    colors = editorFieldColors(),
                )
                error?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(message, color = Aqua, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val lines = guidance.split('\n').map(String::trim).filter(String::isNotEmpty)
                    val problem = validateSkillInput(title, summary, lines)
                    if (problem != null) {
                        error = problem
                    } else {
                        onSave(title.trim(), summary.trim(), lines, SkillOrigin.USER)
                    }
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun editorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Aqua,
    unfocusedBorderColor = CardStroke,
    focusedTextColor = TextHigh,
    unfocusedTextColor = TextHigh,
    focusedLabelColor = Aqua,
    unfocusedLabelColor = TextSoft,
)

/** A skill the user owns: shows what it says, and offers edit and delete. */
@Composable
private fun AuthoredSkillCard(
    skill: SkillDefinition,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardStroke.copy(alpha = 0.28f))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Lightbulb,
                contentDescription = null,
                tint = Aqua,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = skill.title,
                color = TextHigh,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Edit ${skill.title}",
                    tint = TextSoft,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete ${skill.title}",
                    tint = TextSoft,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(text = skill.summary, color = TextSoft, fontSize = 13.sp, lineHeight = 18.sp)
        skill.knowledge.firstOrNull()?.let { firstRule ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (skill.knowledge.size > 1) {
                    "$firstRule  (+${skill.knowledge.size - 1} more)"
                } else {
                    firstRule
                },
                color = TextHigh.copy(alpha = 0.72f),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A built-in playbook: shipped guidance over the app's own tools, so read-only here. */
@Composable
private fun BuiltInSkillCard(skill: SkillDefinition) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardStroke.copy(alpha = 0.16f))
            .padding(14.dp),
    ) {
        Text(
            text = skill.title,
            color = TextHigh,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(text = skill.summary, color = TextSoft, fontSize = 13.sp, lineHeight = 18.sp)
        val tools = skill.requiredTools
        if (tools.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Uses ${tools.size} tool${if (tools.size == 1) "" else "s"}: " +
                    tools.joinToString(", "),
                color = TextSoft.copy(alpha = 0.8f),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = TextSoft,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.weight(1f),
        )
        Text(text = count.toString(), color = TextSoft.copy(alpha = 0.7f), fontSize = 11.sp)
    }
}

@Composable
private fun CenteredMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = TextSoft,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text("Search extensions...", color = TextSoft.copy(alpha = 0.7f), fontSize = 14.sp)
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = TextSoft,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = "Clear search",
                        tint = TextSoft,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Night,
            unfocusedContainerColor = Night,
            focusedBorderColor = Aqua,
            unfocusedBorderColor = CardStroke,
            focusedTextColor = TextHigh,
            unfocusedTextColor = TextHigh,
        ),
    )
}

@Composable
private fun TopBar(
    onBack: () -> Unit,
    onDiscover: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "Back",
                tint = TextHigh,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Extensions",
                color = TextHigh,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Guidance the assistant follows",
                color = TextSoft,
                fontSize = 12.sp,
            )
        }
        IconButton(onClick = onDiscover) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "Discover extensions",
                tint = TextHigh,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
