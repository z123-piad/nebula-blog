package com.nebula.blog.friendlink;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 友链业务逻辑。
 *
 * <h3>为什么前台只返回 ACTIVE</h3>
 *
 * <p>前台友链页是「展示已通过审核的站点」。待审核、失联、已隐藏
 * 的友链不该出现在前台 —— 那是后台管理的数据。所以前台接口
 * 写死 {@code ACTIVE}，后台接口返回全部。
 *
 * <h3>为什么状态流转在 Service 而不是 Controller</h3>
 *
 * <p>「通过审核」是 {@code PENDING → ACTIVE}，「标记失联」是
 * {@code ACTIVE → BROKEN}，这些是业务规则不是 HTTP 语义。
 * 放 Service 里，将来有别的入口（比如定时检测链接可用性）
 * 也能复用。
 *
 * @author nebula
 */
@Service
public class FriendLinkService {

    private final FriendLinkRepository repository;

    public FriendLinkService(FriendLinkRepository repository) {
        this.repository = repository;
    }

    /** 前台展示的友链（已展示状态，按 sort 升序） */
    @Transactional(readOnly = true)
    public List<FriendLinkResponse> listPublic() {
        return repository.findByStatusOrderBySortAsc(FriendLink.Status.ACTIVE)
                .stream().map(FriendLinkResponse::from).toList();
    }

    /** 后台全部友链（按 sort 升序） */
    @Transactional(readOnly = true)
    public List<FriendLinkResponse> listAll() {
        return repository.findAllByOrderBySortAsc()
                .stream().map(FriendLinkResponse::from).toList();
    }

    /**
     * 创建友链。
     *
     * <p>新友链默认 {@code PENDING} —— 即使请求里传了 ACTIVE，
     * 这里也强制改回 PENDING。理由：友链是双方的事，
     * 站长手动添加时也该走一遍「确认」流程，避免手滑直接上线。
     */
    @Transactional
    public FriendLinkResponse create(FriendLinkRequest req) {
        FriendLink f = new FriendLink(req.name(), req.url(), req.description(),
                req.group(), req.sort(), FriendLink.Status.PENDING);
        FriendLink saved = repository.save(f);
        return FriendLinkResponse.from(saved);
    }

    /**
     * 更新友链。
     *
     * <p>状态流转：请求里传了 status 就改，没传保持原样。
     * 和分类的 update 逻辑一致 —— 部分更新。
     */
    @Transactional
    public FriendLinkResponse update(Long id, FriendLinkRequest req) {
        FriendLink f = repository.findById(id)
                .orElseThrow(() -> new FriendLinkNotFoundException(id));

        f.setName(req.name());
        f.setUrl(req.url());
        f.setDescription(req.description());
        f.setGroup(req.group());
        if (req.sort() != null) {
            f.setSort(req.sort());
        }
        if (req.status() != null) {
            f.setStatus(req.status());
        }

        FriendLink saved = repository.save(f);
        return FriendLinkResponse.from(saved);
    }

    /**
     * 删除友链。
     *
     * <p>友链和分类不同：删除没有「下面挂着东西」的顾虑，
     * 所以直接删，不用先检查。
     */
    @Transactional
    public void delete(Long id) {
        FriendLink f = repository.findById(id)
                .orElseThrow(() -> new FriendLinkNotFoundException(id));
        repository.delete(f);
    }

    /**
     * 审核通过（{@code PENDING → ACTIVE}）。
     *
     * <p>单独一个方法而不是让前端传 status：审核是明确的业务动作，
     * 前端传 status 会出现「待审核直接改成失联」这种奇怪路径。
     */
    @Transactional
    public FriendLinkResponse approve(Long id) {
        FriendLink f = repository.findById(id)
                .orElseThrow(() -> new FriendLinkNotFoundException(id));
        f.setStatus(FriendLink.Status.ACTIVE);
        return FriendLinkResponse.from(repository.save(f));
    }

    /**
     * 审核拒绝（{@code PENDING → DISABLED}）。
     *
     * <p>用 DISABLED 而不是物理删除：拒绝的申请可能还要留档，
     * 而且误拒了还能恢复。
     */
    @Transactional
    public FriendLinkResponse reject(Long id) {
        FriendLink f = repository.findById(id)
                .orElseThrow(() -> new FriendLinkNotFoundException(id));
        f.setStatus(FriendLink.Status.DISABLED);
        return FriendLinkResponse.from(repository.save(f));
    }
}
