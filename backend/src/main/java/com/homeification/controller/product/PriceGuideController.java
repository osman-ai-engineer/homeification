package com.homeification.controller.product;

import com.homeification.model.product.PriceGuide;
import com.homeification.model.product.PriceQuestion;
import com.homeification.model.product.ProductRequests.AnswerRequest;
import com.homeification.model.product.ProductRequests.PieceRequest;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Product and Services' price guide, and the questions Sales and Marketing asks about it.
 * Sales and Marketing reads the guide; only Product and Services changes it and answers.
 */
@RestController
@RequestMapping("/api/product")
public class PriceGuideController {

    public static final String READ = "product.price-guide.read";
    public static final String EDIT = "product.price-guide.edit";
    public static final String SEE_QUESTIONS = "product.questions.see";
    public static final String ANSWER = "product.questions.answer";
    private static final String RECORD = "Price guide";

    private final PriceGuideService guide;
    private final AccessService access;

    public PriceGuideController(PriceGuideService guide, AccessService access) {
        this.guide = guide;
        this.access = access;
    }

    @GetMapping("/price-guide")
    PriceGuide guide(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, READ, "read the price guide", RECORD);
        return guide.guide();
    }

    @PostMapping("/price-guide")
    PriceGuide add(@Valid @RequestBody PieceRequest body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, EDIT, "add to the price guide", RECORD);
        guide.add(user, body.name(), body.unit(), body.priceCents());
        return guide.guide();
    }

    @PostMapping("/price-guide/{id}")
    PriceGuide change(@PathVariable int id, @Valid @RequestBody PieceRequest body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, EDIT, "change the price guide", RECORD);
        guide.change(user, id, body.name(), body.unit(), body.priceCents(), body.sold());
        return guide.guide();
    }

    @GetMapping("/questions")
    List<PriceQuestion> questions(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE_QUESTIONS, "see the questions about the price guide", RECORD);
        return guide.questions();
    }

    @PostMapping("/questions/{id}/answer")
    List<PriceQuestion> answer(@PathVariable long id, @Valid @RequestBody AnswerRequest body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, ANSWER, "answer a question about the price guide", RECORD);
        guide.answer(user, id, body.answer());
        return guide.questions();
    }
}
