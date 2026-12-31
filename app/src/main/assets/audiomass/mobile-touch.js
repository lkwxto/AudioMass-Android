(function () {
    let isDraggingWave = false;
    let initialPinchDistance = 0;

    function isWaveformTarget(target) {
        if (!target || !target.closest) return false;
        return Boolean(target.closest('wave, canvas, .pk_wave, .pk_pe'));
    }

    function dispatchMouseEvent(type, touch, target) {
        const mouseEvent = new MouseEvent(type, {
            bubbles: true,
            cancelable: true,
            view: window,
            clientX: touch.clientX,
            clientY: touch.clientY,
            screenX: touch.screenX,
            screenY: touch.screenY,
            button: 0,
            buttons: type === 'mouseup' ? 0 : 1
        });
        target.dispatchEvent(mouseEvent);
    }

    function getPinchDistance(touches) {
        const dx = touches[0].clientX - touches[1].clientX;
        const dy = touches[0].clientY - touches[1].clientY;
        return Math.hypot(dx, dy);
    }

    document.addEventListener('touchstart', function (e) {
        if (!isWaveformTarget(e.target)) return;

        if (e.touches.length === 1) {
            isDraggingWave = true;
            dispatchMouseEvent('mousedown', e.touches[0], e.target);
        } else if (e.touches.length === 2) {
            if (isDraggingWave) {
                dispatchMouseEvent('mouseup', e.touches[0], e.target);
                isDraggingWave = false;
            }
            initialPinchDistance = getPinchDistance(e.touches);
        }
    }, { passive: false });

    document.addEventListener('touchmove', function (e) {
        if (!isWaveformTarget(e.target) && !isDraggingWave) return;

        if (e.touches.length === 1 && isDraggingWave) {
            e.preventDefault();
            dispatchMouseEvent('mousemove', e.touches[0], e.target);
        } else if (e.touches.length === 2 && initialPinchDistance > 0) {
            e.preventDefault();
            const currentDistance = getPinchDistance(e.touches);
            const delta = currentDistance - initialPinchDistance;

            if (Math.abs(delta) > 18) {
                const zoomIn = delta > 0;
                if (window.PKAudioEditor && PKAudioEditor.fireEvent) {
                    PKAudioEditor.fireEvent(zoomIn ? 'RequestZoomIn' : 'RequestZoomOut');
                } else {
                    e.target.dispatchEvent(new WheelEvent('wheel', {
                        bubbles: true,
                        cancelable: true,
                        deltaY: zoomIn ? -100 : 100,
                        ctrlKey: true
                    }));
                }
                initialPinchDistance = currentDistance;
            }
        }
    }, { passive: false });

    document.addEventListener('touchend', function (e) {
        if (isDraggingWave && e.touches.length === 0) {
            isDraggingWave = false;
            dispatchMouseEvent('mouseup', e.changedTouches[0], e.target);
        }
        if (e.touches.length < 2) {
            initialPinchDistance = 0;
        }
    }, { passive: true });
})();
