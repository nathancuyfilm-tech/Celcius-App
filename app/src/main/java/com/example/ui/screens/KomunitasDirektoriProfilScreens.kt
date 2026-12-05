package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.HowToVote
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.ClassRole
import com.example.domain.DomainRules
import com.example.domain.ForumPost
import com.example.domain.Permission
import com.example.domain.Poll
import com.example.domain.UiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.RoleBadge
import com.example.viewmodel.CelciusMainViewModel
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KomunitasScreen(
    viewModel: CelciusMainViewModel,
    initialTab: Int = 0
) {
    val postsState by viewModel.postsState.collectAsStateWithLifecycle()
    val pollsState by viewModel.pollsState.collectAsStateWithLifecycle()
    val selectedPollVotes by viewModel.selectedPollVotes.collectAsStateWithLifecycle()
    val selectedPostComments by viewModel.selectedPostComments.collectAsStateWithLifecycle()

    val canModerate = viewModel.currentRole.hasPermission(Permission.MODERATE_FORUM)
    val canCreatePolls = viewModel.currentRole.hasPermission(Permission.CREATE_POLLS)

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var editingPost by remember { mutableStateOf<ForumPost?>(null) }
    var showPostSheet by remember { mutableStateOf(false) }
    var activePostForComments by remember { mutableStateOf<ForumPost?>(null) }
    var activePoll by remember { mutableStateOf<Poll?>(null) }
    var showCreatePollSheet by remember { mutableStateOf(false) }
    var deletingPost by remember { mutableStateOf<ForumPost?>(null) }
    var deletingPoll by remember { mutableStateOf<Poll?>(null) }

    LaunchedEffect(activePoll) {
        viewModel.selectPoll(activePoll?.id)
    }
    LaunchedEffect(activePostForComments) {
        viewModel.selectPost(activePostForComments?.id)
    }

    if (deletingPost != null) {
        ConfirmActionDialog(
            title = "Hapus Postingan",
            message = "Hapus postingan \"${deletingPost!!.title}\"?",
            confirmLabel = "Hapus",
            onConfirm = {
                viewModel.deletePost(deletingPost!!.id)
                deletingPost = null
            },
            onDismiss = { deletingPost = null }
        )
    }

    if (deletingPoll != null) {
        ConfirmActionDialog(
            title = "Hapus Polling",
            message = "Hapus polling \"${deletingPoll!!.question}\"?",
            confirmLabel = "Hapus",
            onConfirm = {
                viewModel.deletePoll(deletingPoll!!.id)
                deletingPoll = null
            },
            onDismiss = { deletingPoll = null }
        )
    }

    if (showPostSheet) {
        PostFormSheet(
            existing = editingPost,
            onDismiss = { showPostSheet = false },
            onSave = { title, body ->
                viewModel.savePost(editingPost?.id, title, body)
                showPostSheet = false
            }
        )
    }

    if (activePostForComments != null) {
        PostCommentsSheet(
            post = activePostForComments!!,
            comments = selectedPostComments,
            currentUid = viewModel.currentUserId,
            canModerate = canModerate,
            onDismiss = { activePostForComments = null },
            onSendComment = { text -> viewModel.addComment(activePostForComments!!.id, text) },
            onDeleteComment = { commentId -> viewModel.deleteComment(activePostForComments!!.id, commentId) }
        )
    }

    if (activePoll != null) {
        PollDetailSheet(
            poll = activePoll!!,
            votes = selectedPollVotes,
            currentUid = viewModel.currentUserId,
            onDismiss = { activePoll = null },
            onVote = { optionIdx -> viewModel.castVote(activePoll!!.id, optionIdx) }
        )
    }

    if (showCreatePollSheet && canCreatePolls) {
        CreatePollSheet(
            onDismiss = { showCreatePollSheet = false },
            onCreate = { q, opts, exp ->
                viewModel.createPoll(q, opts, exp)
                showCreatePollSheet = false
            }
        )
    }

    Scaffold(
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { editingPost = null; showPostSheet = true },
                    modifier = Modifier.testTag("add_post_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Buat Postingan")
                }
            } else if (canCreatePolls) {
                FloatingActionButton(
                    onClick = { showCreatePollSheet = true },
                    modifier = Modifier.testTag("add_poll_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Buat Polling")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Forum") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Polling") })
            }

            if (selectedTab == 0) {
                when (val ps = postsState) {
                    is UiState.Loading -> LoadingStateView("Memuat forum kelas...")
                    is UiState.Error -> ErrorStateView(ps.message)
                    is UiState.Success -> {
                        val visiblePosts = ps.data.filter { !it.hidden || canModerate || it.authorUid == viewModel.currentUserId }
                        if (visiblePosts.isEmpty()) {
                            EmptyStateView(
                                title = "Belum ada diskusi forum",
                                subtitle = "Mulai diskusi atau tanya jawab bersama teman sekelas.",
                                icon = Icons.Outlined.Forum
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(visiblePosts, key = { it.id }) { post ->
                                    val isAuthor = post.authorUid == viewModel.currentUserId
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { activePostForComments = post },
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(post.authorName, style = MaterialTheme.typography.labelLarge)
                                                RoleBadge(role = ClassRole.fromRaw(post.authorRole))
                                            }
                                            if (post.hidden) {
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Surface(
                                                    color = MaterialTheme.colorScheme.errorContainer,
                                                    shape = MaterialTheme.shapes.small
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text("Disembunyikan Moderator", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(post.title, style = MaterialTheme.typography.titleMedium)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(post.body, style = MaterialTheme.typography.bodyMedium)
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = DomainRules.formatWibDateTime(post.createdAt),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                TextButton(onClick = { activePostForComments = post }) {
                                                    Text("Komentar")
                                                }
                                            }
                                            if (isAuthor || canModerate) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.End
                                                ) {
                                                    if (isAuthor) {
                                                        TextButton(onClick = { editingPost = post; showPostSheet = true }) {
                                                            Text("Ubah")
                                                        }
                                                    }
                                                    if (canModerate) {
                                                        TextButton(onClick = { viewModel.togglePostHidden(post.id, !post.hidden) }) {
                                                            Text(if (post.hidden) "Tampilkan" else "Sembunyikan")
                                                        }
                                                    }
                                                    TextButton(onClick = { deletingPost = post }) {
                                                        Text("Hapus", color = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                when (val pls = pollsState) {
                    is UiState.Loading -> LoadingStateView("Memuat polling...")
                    is UiState.Error -> ErrorStateView(pls.message)
                    is UiState.Success -> {
                        if (pls.data.isEmpty()) {
                            EmptyStateView(
                                title = "Belum ada polling",
                                subtitle = "Polling keputusan kelas akan muncul di sini.",
                                icon = Icons.Outlined.HowToVote
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(pls.data, key = { it.id }) { poll ->
                                    val expired = poll.expiresAt?.toDate()?.before(Date()) == true
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { activePoll = poll },
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (expired) "Polling Berakhir" else "Polling Aktif",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                                                )
                                                Text(
                                                    text = "${poll.options.size} pilihan",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(poll.question, style = MaterialTheme.typography.titleMedium)
                                            if (poll.expiresAt != null) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = "Batas waktu: ${DomainRules.formatWibDateTime(poll.expiresAt)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Button(onClick = { activePoll = poll }) {
                                                    Text("Lihat & Pilih")
                                                }
                                                if (canCreatePolls) {
                                                    TextButton(onClick = { deletingPoll = poll }) {
                                                        Text("Hapus", color = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostFormSheet(
    existing: ForumPost?,
    onDismiss: () -> Unit,
    onSave: (title: String, body: String) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var body by remember { mutableStateOf(existing?.body.orEmpty()) }
    var err by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (existing == null) "Buat Postingan Forum" else "Ubah Postingan", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Isi Diskusi") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    when {
                        title.trim().length < 2 -> err = "Judul minimal 2 karakter."
                        body.trim().length < 2 -> err = "Isi diskusi minimal 2 karakter."
                        else -> onSave(title, body)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Kirim") }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PostCommentsSheet(
    post: ForumPost,
    comments: List<com.example.domain.ForumComment>,
    currentUid: String,
    canModerate: Boolean,
    onDismiss: () -> Unit,
    onSendComment: (String) -> Unit,
    onDeleteComment: (String) -> Unit
) {
    var commentText by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(post.title, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Text(post.body, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))
            Text("Komentar (${comments.size})", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (comments.isEmpty()) {
                    Text(
                        text = "Belum ada komentar. Jadilah yang pertama menanggapi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    comments.forEach { c ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(c.authorName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    if (c.authorUid == currentUid || canModerate) {
                                        Text(
                                            text = "Hapus",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.clickable { onDeleteComment(c.id) }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(c.body, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    label = { Text("Tulis komentar") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (commentText.isNotBlank()) {
                            onSendComment(commentText)
                            commentText = ""
                        }
                    }
                ) { Text("Kirim") }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PollDetailSheet(
    poll: Poll,
    votes: List<com.example.domain.PollVote>,
    currentUid: String,
    onDismiss: () -> Unit,
    onVote: (Int) -> Unit
) {
    val myVote = votes.firstOrNull { it.userId == currentUid }
    val expired = poll.expiresAt?.toDate()?.before(Date()) == true
    val totalVotes = votes.size

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(poll.question, style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Total suara: $totalVotes" + if (expired) " • Polling telah berakhir" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            poll.options.forEachIndexed { idx, optLabel ->
                val count = votes.count { it.optionIndex.toInt() == idx }
                val ratio = if (totalVotes == 0) 0f else count.toFloat() / totalVotes.toFloat()
                val pct = (ratio * 100).toInt()
                val isMyChoice = myVote?.optionIndex?.toInt() == idx

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = myVote == null && !expired) { onVote(idx) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isMyChoice) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                if (isMyChoice) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = "Pilihan Anda", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(optLabel, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            }
                            Text("$pct% ($count)", style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth().height(6.dp))
                    }
                }
            }

            if (myVote != null) {
                Text(
                    text = "Anda sudah memberikan suara. Suara tidak dapat diubah atau dihapus.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePollSheet(
    onDismiss: () -> Unit,
    onCreate: (question: String, options: List<String>, expiresAt: Timestamp?) -> Unit
) {
    val wib = remember { TimeZone.getTimeZone("Asia/Jakarta") }
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var hasExpiry by remember { mutableStateOf(false) }
    var expiryStr by remember {
        mutableStateOf(
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = wib }
                .format(Date(System.currentTimeMillis() + 24L * 3600 * 1000))
        )
    }
    var err by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Buat Polling Kelas", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("Pertanyaan Polling") }, modifier = Modifier.fillMaxWidth())

            options.forEachIndexed { idx, opt ->
                OutlinedTextField(
                    value = opt,
                    onValueChange = { options[idx] = it },
                    label = { Text("Pilihan ${idx + 1}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (options.size < 10) {
                TextButton(onClick = { options.add("") }) {
                    Text("+ Tambah Pilihan (maks 10)")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = hasExpiry, onCheckedChange = { hasExpiry = it })
                Text("Atur batas waktu polling (WIB)")
            }
            if (hasExpiry) {
                OutlinedTextField(
                    value = expiryStr,
                    onValueChange = { expiryStr = it },
                    label = { Text("Batas Waktu (YYYY-MM-DD HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    val cleanOpts = options.map { it.trim() }.filter { it.isNotEmpty() }
                    val parsedExpiry = if (hasExpiry) {
                        try {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
                                timeZone = wib
                                isLenient = false
                            }.parse(expiryStr.trim())?.let { Timestamp(it) }
                        } catch (_: Exception) {
                            null
                        }
                    } else null

                    when {
                        question.trim().length < 3 -> err = "Pertanyaan minimal 3 karakter."
                        cleanOpts.size !in 2..10 -> err = "Isi minimal 2 pilihan dan maksimal 10 pilihan."
                        hasExpiry && parsedExpiry == null -> err = "Format tanggal batas waktu harus YYYY-MM-DD HH:mm."
                        else -> onCreate(question, cleanOpts, parsedExpiry)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Publikasikan Polling") }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun DirektoriScreen(viewModel: CelciusMainViewModel) {
    val state by viewModel.directoryState.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            placeholder = { Text("Cari nama atau peran anggota...") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("directory_search_input")
        )

        when (val s = state) {
            is UiState.Loading -> LoadingStateView("Memuat direktori kelas...")
            is UiState.Error -> ErrorStateView(s.message)
            is UiState.Success -> {
                val filtered = s.data.filter {
                    val q = search.trim().lowercase()
                    q.isEmpty() || it.fullName.lowercase().contains(q) || it.roleEnum().label.lowercase().contains(q)
                }
                if (filtered.isEmpty()) {
                    EmptyStateView(
                        title = "Anggota tidak ditemukan",
                        subtitle = "Coba kata kunci pencarian lain.",
                        icon = Icons.Outlined.Contacts
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.rosterId }) { member ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(member.fullName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        RoleBadge(role = member.roleEnum())
                                    }
                                    if (!member.bio.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(member.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (member.optedIn) {
                                        if (!member.contactEmail.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text("Email: ${member.contactEmail}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (!member.contactPhone.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text("Telepon: ${member.contactPhone}", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfilScreen(
    viewModel: CelciusMainViewModel,
    userEmail: String?,
    onOpenNotifications: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val dirState by viewModel.directoryState.collectAsStateWithLifecycle()
    val myDir = (dirState as? UiState.Success)?.data?.firstOrNull { it.rosterId == viewModel.rosterEntry.id }

    var optedIn by remember(myDir) { mutableStateOf(myDir?.optedIn ?: false) }
    var contactEmail by remember(myDir) { mutableStateOf(myDir?.contactEmail ?: userEmail.orEmpty()) }
    var contactPhone by remember(myDir) { mutableStateOf(myDir?.contactPhone.orEmpty()) }
    var bio by remember(myDir) { mutableStateOf(myDir?.bio.orEmpty()) }

    var showReleaseDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    if (showReleaseDialog) {
        ConfirmActionDialog(
            title = "Ganti nama / keluar identitas?",
            message = "Klaim identitas saat ini akan dilepas agar Anda dapat memverifikasi nama & NIM lain.",
            confirmLabel = "Lepas Klaim",
            onConfirm = { showReleaseDialog = false; viewModel.releaseClaim() },
            onDismiss = { showReleaseDialog = false }
        )
    }
    if (showSignOutDialog) {
        ConfirmActionDialog(
            title = "Keluar Akun?",
            message = "Anda akan keluar dari sesi Google di perangkat ini.",
            confirmLabel = "Keluar",
            onConfirm = { showSignOutDialog = false; onSignOut() },
            onDismiss = { showSignOutDialog = false }
        )
    }
    if (showDeleteAccountDialog) {
        ConfirmActionDialog(
            title = "Hapus Akun Permanen?",
            message = "Klaim identitas, progres tugas pribadi, dan akun autentikasi Anda akan dihapus. Riwayat transaksi kas kelas tetap dipertahankan secara anonim.",
            confirmLabel = "Hapus Akun",
            onConfirm = { showDeleteAccountDialog = false; viewModel.deleteMyAccount() },
            onDismiss = { showDeleteAccountDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(viewModel.currentName, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Akhiran NIM: ${viewModel.rosterEntry.nimSuffix}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!userEmail.isNullOrBlank()) {
                                Text(
                                    text = userEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        RoleBadge(role = viewModel.currentRole)
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Hak Akses Peran (${viewModel.currentRole.label})", style = MaterialTheme.typography.titleMedium)
                    viewModel.currentRole.capabilityDescriptions().forEach { desc ->
                        Text("• $desc", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Privasi & Direktori", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tampilkan email/nomor HP di Direktori",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = optedIn, onCheckedChange = { optedIn = it })
                    }
                    if (optedIn) {
                        OutlinedTextField(
                            value = contactEmail,
                            onValueChange = { contactEmail = it },
                            label = { Text("Email Publik") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = contactPhone,
                            onValueChange = { contactPhone = it },
                            label = { Text("No. HP / WhatsApp") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("Bio Singkat Opsional") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { viewModel.updateMyDirectoryProfile(optedIn, contactEmail, contactPhone, bio) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Simpan Preferensi Direktori")
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.fillMaxWidth().testTag("profile_notifications_button")
                ) {
                    Icon(Icons.Outlined.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pengaturan & Riwayat Notifikasi")
                }

                OutlinedButton(
                    onClick = { showReleaseDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("profile_release_claim_button")
                ) {
                    Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ganti nama / keluar")
                }

                OutlinedButton(
                    onClick = { showSignOutDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("profile_sign_out_button")
                ) {
                    Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Keluar Akun Google")
                }

                Button(
                    onClick = { showDeleteAccountDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().testTag("profile_delete_account_button")
                ) {
                    Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Hapus Akun")
                }
            }
        }
    }
}
