package org.example.bugtracker.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.bugtracker.DTOs.AttachmentDownload;
import org.example.bugtracker.DTOs.AttachmentResponse;
import org.example.bugtracker.DTOs.ChangeHistoryResponse;
import org.example.bugtracker.DTOs.CommentResponse;
import org.example.bugtracker.entity.*;
import org.example.bugtracker.entity.enums.ProjectStatus;
import org.example.bugtracker.repository.*;
import org.example.bugtracker.security.AccessDecision;
import org.example.bugtracker.security.UserContext;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class BugContentService {

    private final BugRepository bugRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final CommentRepository commentRepository;
    private final AttachmentRepository attachmentRepository;
    private final ChangeHistoryRepository changeHistoryRepository;

    private final AccessControlService accessControlService;
    private final ChangeHistoryService changeHistoryService;
    private final FileStorageService fileStorageService;

    private final EntityManager entityManager;

    public Comment addComment(
            UserContext user,
            UUID bugId,
            String text
    ) {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        requireActiveProject(bug.getProject());
        validateComment(text);

        User author = findUser(user.userId());

        Comment comment = new Comment();
        comment.setBug(bug);
        comment.setAuthor(author);
        comment.setContent(text);

        Comment savedComment = commentRepository.save(comment);

        changeHistoryService.recordBugChange(
                bug,
                author,
                "comment." + savedComment.getId(),
                null,
                text
        );

        commentRepository.flush();

        return savedComment;
    }

    public Comment editComment(
            UserContext user,
            UUID commentId,
            String text
    ) {
        accessControlService.lockUserForOperation(user);

        Comment comment = commentRepository
                .findByIdAndDeletedAtIsNull(commentId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Comment not found"
                ));

        Bug bug = findBugForUpdate(comment.getBug().getId());

        entityManager.refresh(
                comment,
                LockModeType.PESSIMISTIC_WRITE
        );

        if (comment.getDeletedAt() != null) {
            throw new EntityNotFoundException("Comment not found");
        }

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        requireActiveProject(bug.getProject());

        if (!comment.getAuthor().getId().equals(user.userId())) {
            throw new AccessDeniedException(
                    "Only the author can edit the comment"
            );
        }

        validateComment(text);

        String oldContent = comment.getContent();

        comment.setContent(text);

        changeHistoryService.recordBugChange(
                bug,
                findUser(user.userId()),
                "comment." + comment.getId(),
                oldContent,
                text
        );

        commentRepository.flush();

        return comment;
    }

    public Attachment addAttachment(
            UserContext user,
            UUID bugId,
            MultipartFile file
    ) {
        accessControlService.lockUserForOperation(user);

        Bug bug = findBugForUpdate(bugId);

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        requireActiveProject(bug.getProject());

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }

        String fileName = file.getOriginalFilename();

        if (fileName == null
                || fileName.isBlank()
                || fileName.length() > 255) {
            throw new IllegalArgumentException(
                    "Invalid file name"
            );
        }

        String contentType = file.getContentType();

        if (contentType == null || contentType.isBlank()) {
            contentType = "application/octet-stream";
        }

        if (contentType.length() > 255) {
            throw new IllegalArgumentException(
                    "Invalid content type"
            );
        }

        User uploader = findUser(user.userId());

        UUID fileRef = fileStorageService.storeFile(file);

        registerFileRollback(fileRef);

        Attachment attachment = new Attachment();
        attachment.setBug(bug);
        attachment.setUploadedBy(uploader);
        attachment.setFileName(fileName);
        attachment.setFileRef(fileRef);
        attachment.setContentType(contentType);
        attachment.setFileSize(file.getSize());

        Attachment savedAttachment =
                attachmentRepository.save(attachment);

        changeHistoryService.recordBugChange(
                bug,
                uploader,
                "attachment." + savedAttachment.getId(),
                null,
                fileName
        );

        attachmentRepository.flush();

        return savedAttachment;
    }

    @Transactional(readOnly = true)
    public List<ChangeHistoryResponse> viewHistory(
            UserContext user,
            UUID bugId
    ) {
        Bug bug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        return changeHistoryRepository
                .findAllByBugIdOrderByChangedAtDesc(bugId)
                .stream()
                .map(ChangeHistoryResponse::mapToResponse)
                .toList();
    }

    private Bug findBugForUpdate(UUID bugId) {
        Bug existingBug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        UUID projectId = existingBug.getProject().getId();

        Project project = projectRepository
                .findByIdForUpdate(projectId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Project not found"
                ));

        entityManager.refresh(
                project,
                LockModeType.PESSIMISTIC_WRITE
        );

        Bug bug = bugRepository
                .findByIdForUpdate(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        entityManager.refresh(
                bug,
                LockModeType.PESSIMISTIC_WRITE
        );

        if (bug.getDeletedAt() != null) {
            throw new EntityNotFoundException("Bug not found");
        }

        return bug;
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "User not found"
                ));
    }

    private void requireAccess(AccessDecision decision) {
        if (!decision.allowed()) {
            throw new AccessDeniedException(decision.reason());
        }
    }

    private void requireActiveProject(Project project) {
        if (project.getStatus() != ProjectStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Project is not active"
            );
        }
    }

    private void validateComment(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(
                    "Comment cannot be empty"
            );
        }
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> getComments(
            UserContext user,
            UUID bugId
    ) {
        Bug bug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        return commentRepository
                .findAllByBugIdAndDeletedAtIsNullOrderByCreatedAtAsc(bugId)
                .stream()
                .map(CommentResponse::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponse> getAttachments(
            UserContext user,
            UUID bugId
    ) {
        Bug bug = bugRepository
                .findByIdAndDeletedAtIsNull(bugId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Bug not found"
                ));

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        return attachmentRepository
                .findAllByBugIdOrderByUploadedAtAsc(bugId)
                .stream()
                .map(AttachmentResponse::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AttachmentDownload downloadAttachment(
            UserContext user,
            UUID attachmentId
    ) {
        Attachment attachment = attachmentRepository
                .findById(attachmentId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Attachment not found"
                ));

        Bug bug = attachment.getBug();

        if (bug.getDeletedAt() != null) {
            throw new EntityNotFoundException("Bug not found");
        }

        requireAccess(
                accessControlService.checkProjectMember(
                        user,
                        bug.getProject().getId()
                )
        );

        Resource resource = fileStorageService.retrieveFile(
                attachment.getFileRef()
        );

        return new AttachmentDownload(
                resource,
                attachment.getFileName()
        );
    }

    private void registerFileRollback(UUID fileRef) {
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            try {
                                fileStorageService.removeFile(fileRef);
                            } catch (RuntimeException e) {
                                log.error(
                                        "Failed to remove orphan file {}",
                                        fileRef,
                                        e
                                );
                            }
                        }
                    }
                }
        );
    }
}