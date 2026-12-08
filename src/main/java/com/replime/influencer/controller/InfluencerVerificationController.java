package com.replime.influencer.controller;

import com.replime.influencer.dto.RequestVerificationDTO;
import com.replime.influencer.dto.ResponseVerificationDTO;
import com.replime.influencer.service.InfluencerVerificationService;
import org.apache.coyote.Response;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("influencer/verify")
public class InfluencerVerificationController {
    @Autowired
    private InfluencerVerificationService influencerVerificationService;

    @PostMapping("/request")
    public ResponseVerificationDTO requestVerification(@RequestBody RequestVerificationDTO requestVerificationDTO,
                                                       @RequestHeader("Authorization") String token) {
        ResponseVerificationDTO response = influencerVerificationService.requestVerification(
                requestVerificationDTO.getChannelUrl(), token);
        return response;
    }
    @PostMapping("/confirm")
    public ResponseEntity<ResponseVerificationDTO> confirmVerification(@RequestHeader("Authorization") String token) {
        return ResponseEntity.ok(influencerVerificationService.confirmVerification(token));
    }
}
