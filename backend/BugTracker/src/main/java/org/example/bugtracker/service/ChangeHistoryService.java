package org.example.bugtracker.service;

import lombok.RequiredArgsConstructor;
import org.example.bugtracker.entity.Bug;
import org.example.bugtracker.entity.ChangeHistory;
import org.example.bugtracker.entity.Release;
import org.example.bugtracker.entity.User;
import org.example.bugtracker.repository.ChangeHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ChangeHistoryService {
    private final ChangeHistoryRepository changeHistoryRepository;
    public void recordBugChange(Bug bug, User changedBy, String fieldName, Object oldValue, Object newValue){
        if(Objects.equals(oldValue, newValue)){
            return;
        }
        ChangeHistory history = new ChangeHistory(fieldName, stringify(oldValue), stringify(newValue), changedBy, bug, null);
        changeHistoryRepository.save(history);
    }

    public void recordReleaseChange(Release release, User changedBy, String fieldName, Object oldValue, Object newValue){
        if(Objects.equals(oldValue,newValue)){
            return;
        }
        ChangeHistory history = new ChangeHistory(fieldName, stringify(oldValue), stringify(newValue), changedBy, null, release);
        changeHistoryRepository.save(history);
    }

    private String stringify(Object value) {
        return value == null ? null : value.toString();
    }
}
